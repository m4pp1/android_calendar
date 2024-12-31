package com.mappy.widgets.weather.activity;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.Checkable;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.IdRes;
import androidx.annotation.LayoutRes;
import androidx.fragment.app.FragmentActivity;

import com.mappy.widgets.R;
import com.mappy.widgets.common.Alarm;
import com.mappy.widgets.common.FLogger;
import com.mappy.widgets.common.LogViewActivity;
import com.mappy.widgets.common.Preferences;
import com.mappy.widgets.weather.forecast.Cache;
import com.mappy.widgets.weather.forecast.Record;
import com.mappy.widgets.weather.forecast.Query;
import com.mappy.widgets.weather.widget.WeatherIcons;
import com.mappy.widgets.weather.widget.WeatherWidget;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;

public class Configure
    extends FragmentActivity
    implements WeatherIcons.Callback, Query.Callback
{
    private static final String TAG = "Weather.Configure";

    //
    // public
    //

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        mWidgetId = getIntent().getIntExtra("widgetId", -1);
        mCache = WeatherWidget.mCache.get(mWidgetId); // if widget is unloaded, afaics will instantiate a WeatherWidget to call static methods

        setContentView(R.layout.weather_config);

        new WeatherIcons(this, true, this).execute();
    }

    @Override
    protected void onResume()
    {
        super.onResume();

        // get the cache again and rebuild the ui
        mCache = WeatherWidget.mCache.get(mWidgetId);
        new WeatherIcons(this, true, this).execute();
    }

    // WeatherIcons.Callback
    public void Completed(HashMap<WeatherIcons.Key, WeatherIcons.Condition> conditions)
    {
        mConditions = conditions;
        this.runOnUiThread(this::CompletedOnMainThread);
    }

    private void CompletedOnMainThread()
    {
        ConfigureTextAndEnabled(WeatherWidget.AlarmConfig, R.id.widget_cfg_widget_alarm_enabled, R.id.widget_cfg_widget_alarm_time);
        ConfigureTextAndEnabled(Cache.AlarmConfig, R.id.widget_cfg_forecast_alarm_enabled, R.id.widget_cfg_forecast_alarm_time);

        // get records
        if (mCache == null)
        {
            // widget not found in cache, so cache is bad
        }
        else
        {
            Date date = GetAlignedDate();
            int row = -1;

            Record[] records = mCache.GetCachedRecords();
            mRecords = new ArrayList<>();
            if (records != null)
            {
                for (int i = 0; i < records.length; ++i)
                {
                    Record record = records[i];

                    if (record.mDate.equals(date))
                        row = i;

                    mRecords.add(record);
                }
            }

            // list
            ListView listView = findViewById(R.id.weather_cfg_list);
            mAdapter = new Adapter(this, R.layout.weather_config_row, R.id.weather_cfg_list, mRecords);
            listView.setAdapter(mAdapter);
            if (row != -1)
                listView.setSelection(row);
        }

        // widget id
        TextView widgetIdTextView = findViewById(R.id.weather_cfg_id);
        widgetIdTextView.setText(Integer.toString(mWidgetId));

        //
        Button locationButton = findViewById(R.id.weather_cfg_loc);
        if (mCache != null)
        {
            locationButton.setText(mCache.GetLocationName());
            locationButton.setOnClickListener(v ->
            {
                Intent intent = new Intent(this, LocationSelect.class);
                intent.putExtra("widgetId", mWidgetId);
                startActivity(intent);
            });
        }
        else
            locationButton.setText("no cache");

        // header
        LinearLayout linearLayout = findViewById(R.id.weather_cfg_header);
        if (mAdapter != null)
            mAdapter.setColumnHeaders(linearLayout);

        // debug
        CheckBox debugsCheckBox = findViewById(R.id.weather_cfg_debugs);
        boolean debugs = Preferences.GetBool(this, "debug", false);
        debugsCheckBox.setChecked(debugs);
        debugsCheckBox.setOnCheckedChangeListener(
            (buttonView, isChecked) ->
            {
                ShowDebugs(isChecked);
                Preferences.SetBool(this, "debug", isChecked);
            });
        ShowDebugs(debugsCheckBox.isChecked());

        // load cache
        Button loadCacheButton = findViewById(R.id.weather_cfg_load_cache);
        loadCacheButton.setEnabled(mCache == null);
        loadCacheButton.setOnClickListener(v ->
        {
            if (mWidgetId == -1)
                FLogger.Log(TAG, "mWidgetId == -1");
            else
            {
                // to avoid callback complications involving the main widget,
                // we'll just create our own local cache here
                mCache = new Cache(this, mWidgetId);
                // cache load is synchronous, so it's fine to request immediately
                mCache.Request(this);
            }
        });

        // show logs
        Button showLogsButton = findViewById(R.id.weather_cfg_logs);
        showLogsButton.setOnClickListener(v ->
        {
            Intent intent = new Intent(this, LogViewActivity.class);
            startActivity(intent);
        });
    }

    //
    // private
    //

    int mWidgetId;
    HashMap<WeatherIcons.Key, WeatherIcons.Condition> mConditions;
    ArrayList<Record> mRecords;
    Adapter mAdapter;
    Cache mCache;

    void ConfigureTextAndEnabled(Alarm.Config config, @IdRes int idEnabled, @IdRes int idTime)
    {
        Calendar alarmTime = Alarm.getNextTime(this, config);

        CheckBox checkBox = findViewById(idEnabled);
        checkBox.setChecked(Alarm.isSet(this, config));

        TextView textView = findViewById(idTime);
        String text = "?";
        if (alarmTime != null)
        {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm");
            Date date = new Date();
            date.setTime(alarmTime.getTimeInMillis());

            text = format.format(date) + " " + this.getString(R.string.weather_approx_suffix);
        }
        textView.setText(text);
    }

    void ShowDebugs(boolean showDebugs)
    {
        LinearLayout layout = findViewById(R.id.weather_cfg_debug_group);
        layout.setVisibility(showDebugs ? View.VISIBLE : View.GONE);
    }

    // forecast.Query.Callback (fka WeatherForecast.Callback)
    @Override
    public void ForecastComplete(Record[] records)
    {
        this.runOnUiThread(this::CompletedOnMainThread);
    }

    static Date GetAlignedDate()
    {
        Calendar now = Calendar.getInstance();
        now.set(Calendar.MINUTE, 0);
        now.set(Calendar.SECOND, 0);
        now.set(Calendar.MILLISECOND, 0);

        Date dateNow = new Date();
        dateNow.setTime(now.getTimeInMillis());
        return dateNow;
    }

    class Adapter extends ArrayAdapter<Record>
    {
        public Adapter(
            Context applicationContext,
            @LayoutRes int resource,
            @IdRes int textViewResourceId,
            ArrayList<Record> records)
        {
            super(applicationContext, resource, textViewResourceId, records);

            mInflater = LayoutInflater.from(applicationContext);
        }

        @Override
        public View getView(int position, View view, ViewGroup parent)
        {
            view = mInflater.inflate(R.layout.weather_config_row, null);

            Record record = getItem(position);
            Date dateNow = GetAlignedDate();

            WeatherIcons.Key key = new WeatherIcons.Key(record.mWMOCode, !record.IsDay());
            WeatherIcons.Condition condition = mConditions.get(key);

            TextView timeTextView         = view.findViewById(R.id.weatherrow_col_time);
            TextView rainChanceTextView   = view.findViewById(R.id.weatherrow_col_rain_chance);
            TextView rainMMTextView       = view.findViewById(R.id.weatherrow_col_rain_mm);
            ImageView iconImageView       = view.findViewById(R.id.weatherrow_col_icon);
            TextView tempActualTextView   = view.findViewById(R.id.weatherrow_col_temp_actual);
            TextView windSpeedTextView    = view.findViewById(R.id.weatherrow_col_windspeed);
            ImageView nowImageView        = view.findViewById(R.id.weatherrow_col_now );

            SimpleDateFormat shortDateFormat = new SimpleDateFormat("EEE\ndd MMM\nHH:mm");
            timeTextView.setText(shortDateFormat.format(record.mDate));
            rainChanceTextView.setText(Integer.toString(record.mRainChance) + "%");
            rainMMTextView.setText((record.mRainMM > 0) ? Double.toString(record.mRainMM) : "-");
            tempActualTextView.setText(Double.toString(record.mTempActual));
            windSpeedTextView.setText(Double.toString(record.mWindSpeed));
            iconImageView.setImageResource(condition.mResource);
            if (record.mDate.equals(dateNow))
                nowImageView.setImageResource(android.R.drawable.btn_star_big_on);
            else
                nowImageView.setImageResource(0);

            return view;
        }

        public void setColumnHeaders(LinearLayout linearLayout)
        {
            int backgroundColor = getResources().getColor(R.color.colorBorder);
            linearLayout.setBackgroundColor(backgroundColor);

            TextView time = linearLayout.findViewById(R.id.weatherrow_col_time);
            time.setText("Time");

            TextView rainChance = linearLayout.findViewById(R.id.weatherrow_col_rain_chance);
            rainChance.setText("Rain\n%");

            TextView rainMM = linearLayout.findViewById(R.id.weatherrow_col_rain_mm);
            rainMM.setText("Rain\nmm");

            ImageView icon = linearLayout.findViewById(R.id.weatherrow_col_icon);
            icon.setImageResource(R.drawable.weather_d_01);
            icon.setVisibility(View.INVISIBLE); // INVISIBLE but not GONE

            TextView tempActual = linearLayout.findViewById(R.id.weatherrow_col_temp_actual);
            tempActual.setText("Temp\n°C");

            TextView windSpeed = linearLayout.findViewById(R.id.weatherrow_col_windspeed);
            windSpeed.setText("Wind\nkm/h");
        }

        LayoutInflater mInflater;
    };
}
