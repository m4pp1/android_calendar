package com.mappy.calendar.application;

import static com.mappy.calendar.widget.CalendarWidget.updateAppWidget;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.loader.content.CursorLoader;
import androidx.loader.content.Loader;

import android.provider.CalendarContract;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ListView;
import android.widget.Spinner;

import com.mappy.calendar.util.CalendarPreferences;
import com.mappy.loglib.LogViewActivity;
import com.mappy.calendar.R;
import com.mappy.calendar.widget.CalendarWidget;

import java.util.ArrayList;
import java.util.List;

public class PreferencesActivity
    extends AppCompatActivity
    implements Loader.OnLoadCompleteListener<Cursor>
{
    private static final String TAG = "Preferences.Activity";

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.prefs);

        Toolbar toolbar = findViewById(R.id.prefs_toolbar);
        setSupportActionBar(toolbar);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        try
        {
            PackageInfo packageInfo = getPackageManager().getPackageInfo(getPackageName(), 0);
            toolbar.setTitle(
                getResources().getString(R.string.act_menu_preferences) + " (v" + packageInfo.versionName + ")");
        }
        catch (Exception ignored)
        {
        }

        Button saveButton = findViewById(R.id.prefs_save_button);
        saveButton.setOnClickListener(view -> SaveSettings());

        int action = CalendarPreferences.GetWidgetClickAction(this);
        mWidgetClickActionSpinner = findViewById(R.id.prefs_widget_action_spinner);
        mWidgetClickActionSpinner.setSelection(action);

        if (CalendarActivity.EnumAccountsMethod == CalendarActivity.EEnumAccountsMethod.ENUM_ACCOUNTS_CHOOSE_FROM_GMS_POPUP)
        {
            boolean alwaysChoose = CalendarPreferences.GetAlwaysChooseAccountsDefault(this);

            mAlwaysChooseAccountCheckbox = findViewById(R.id.prefs_refresh_checkbox);
            mAlwaysChooseAccountCheckbox.setChecked(alwaysChoose);
            mAlwaysChooseAccountCheckbox.setOnCheckedChangeListener((compoundButton, b) -> SaveSettings());
        }
        else
        {
            View refreshSection = findViewById(R.id.prefs_refresh_section);
            refreshSection.setVisibility(View.GONE);
            mAlwaysChooseAccountCheckbox = null;
        }

        mCalendarsListView = findViewById(R.id.prefs_calendars_list);
        LoadCalendars();

        mColorsSpinner = findViewById(R.id.prefs_colors_spinner);
        mColorsSpinner.setSelection(CalendarPreferences.GetColorsMode(this));

        Button showLogsButton = findViewById(R.id.prefs_button_show_logs);
        showLogsButton.setOnClickListener(v ->
        {
            Intent intent = new Intent(this, LogViewActivity.class);
            startActivity(intent);
        });
    }

    // toolbar
    @Override
    public boolean onSupportNavigateUp()
    {
        onBackPressed();
        return true;
    }

    void SaveSettings()
    {
        // widget option
        int widgetOption = mWidgetClickActionSpinner.getSelectedItemPosition();
        CalendarPreferences.SetWidgetClickAction(this, widgetOption);

        // refresh option
        if (mAlwaysChooseAccountCheckbox != null)
        {
            boolean alwaysChoose = mAlwaysChooseAccountCheckbox.isChecked();
            CalendarPreferences.SetAlwaysChooseAccountsDefault(this, alwaysChoose);
        }

        // enabled calendars
        ArrayList<String> disabledCalendars = new ArrayList<>();
        for(CalendarDef calendarDef : mCalendars)
            if (!calendarDef.mEnabled)
                disabledCalendars.add(calendarDef.mName);
        CalendarPreferences.SetDisabledCalendars(this, disabledCalendars);

        // colors
        int colorsMode = mColorsSpinner.getSelectedItemPosition();
        CalendarPreferences.SetColorsMode(this, colorsMode);

        // refresh widget to update click intent
        // (this is probably avoidable if we give the widget a proxy intent instead)
        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(this);
        int[] ids = appWidgetManager.getAppWidgetIds(new ComponentName(this, CalendarWidget.class));
        for(int id : ids)
            updateAppWidget(this, appWidgetManager, id);

        onBackPressed();
    }

    Spinner mWidgetClickActionSpinner;
    ListView mCalendarsListView;
    CheckBox mAlwaysChooseAccountCheckbox;
    Spinner mColorsSpinner;

    //
    // calendar iteration
    //

    CursorLoader mCursorLoader;

    void LoadCalendars()
    {
        String[] EVENT_PROJECTION = new String[]
                {
                        CalendarContract.Calendars._ID,
                        CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                };
        Uri.Builder uriBuilder = CalendarContract.Calendars.CONTENT_URI.buildUpon();
        Uri uri = uriBuilder.build();
        mCursorLoader = new CursorLoader(this, uri, EVENT_PROJECTION, null, null, null);
        mCursorLoader.registerListener(0, this);
        mCursorLoader.startLoading();
    }

    // Loader.OnLoadCompleteListener<Cursor>
    @Override
    public void onLoadComplete(@NonNull Loader<Cursor> loader, Cursor data)
    {
        List<String> disabledCalendars = CalendarPreferences.GetDisabledCalendars(this);

        Log.d(TAG, "Dumping calendars");
        mCalendars.clear();
        while (data.moveToNext())
        {
            long calendarId = data.getLong(0);
            String title = data.getString(1);

            Log.d(TAG, "- " + calendarId + ": " + title);

            CalendarDef calendarDef = new CalendarDef();
            calendarDef.mID = calendarId;
            calendarDef.mName = title;
            calendarDef.mEnabled = !disabledCalendars.contains(title);
            mCalendars.add(calendarDef);
        }

        mCursorLoader.unregisterListener(this);
        mCursorLoader.cancelLoad();
        mCursorLoader.stopLoading();
        mCursorLoader.reset();

        mCalendarsListView.setAdapter(new CalendarAdapter(this, R.layout.prefs_calendar_row, mCalendars));
    }

    class CalendarAdapter extends ArrayAdapter<CalendarDef>
    {
        public CalendarAdapter(@NonNull Context context, int resource, ArrayList<CalendarDef> events)
        {
            super(context, resource, events);
        }

        @Override
        public View getView(int position, View view, ViewGroup parent)
        {
            View calendarView = getLayoutInflater().inflate(R.layout.prefs_calendar_row, null);

            CalendarDef calendarDef = getItem(position);

            CheckBox checkBox = calendarView.findViewById(R.id.prefs_calendar_row_checkbox);
            checkBox.setText(calendarDef.mName);
            checkBox.setChecked(calendarDef.mEnabled);
            checkBox.setOnCheckedChangeListener(
                (compoundButton, checked) ->
                {
                    calendarDef.mEnabled = checked;
                });

            return calendarView;
        }
    }

    static class CalendarDef
    {
        long mID;
        String mName;
        boolean mEnabled;
    }
    ArrayList<CalendarDef> mCalendars = new ArrayList<>();
}