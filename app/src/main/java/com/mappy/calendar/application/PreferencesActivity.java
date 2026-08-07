package com.mappy.calendar.application;

import static com.mappy.calendar.widget.CalendarWidget.updateAppWidget;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.SeekBar;
import android.widget.Spinner;

import com.mappy.calendar.util.CalendarPreferences;
import com.mappy.loglib.LogViewActivity;
import com.mappy.calendar.R;
import com.mappy.calendar.widget.CalendarWidget;

public class PreferencesActivity
    extends AppCompatActivity
{
    private static final String TAG = "Preferences.Activity";
    private static final float ProgressScale = 100.0f;
    private static final float NoBrightness = -1.0f;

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

        Button manageCalendars = findViewById(R.id.manage_calendars);
        AppCompatActivity thisActivity = this;
        manageCalendars.setOnClickListener(v ->
            {
                Intent intent = new Intent(thisActivity, SelectActivity.class);
                startActivity(intent);
            });

        mColorsSpinner = findViewById(R.id.prefs_colors_spinner);
        mColorsSpinner.setSelection(CalendarPreferences.GetColorsMode(this));

        Button showLogsButton = findViewById(R.id.prefs_button_show_logs);
        showLogsButton.setOnClickListener(v ->
        {
            Intent intent = new Intent(this, LogViewActivity.class);
            startActivity(intent);
        });

        mBrightnessValue = findViewById(R.id.prefs_brightness_slider);
        mBrightnessValue.setMax((int)ProgressScale);
        mBrightnessValue.setProgress((int)(CalendarPreferences.GetActivityBrightnessValue(this) * ProgressScale));
        mBrightnessValue.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener()
        {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser)
            {
                OnBrightnessValueChanged();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar)
            {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar)
            {
            }
        });
        mBrightnessEnable = findViewById(R.id.prefs_brightness_enable);
        mBrightnessEnable.setOnClickListener(this::OnBrightnessEnableChanged);
        mBrightnessEnable.setChecked(CalendarPreferences.GetActivityBrightnessEnable(this));
        OnBrightnessEnableChanged(null);

        mRealEventWidthCheckBox = findViewById(R.id.prefs_real_event_width);
        mRealEventWidthCheckBox.setChecked(CalendarPreferences.GetActivityRealEventWidth(this));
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

        // colors
        int colorsMode = mColorsSpinner.getSelectedItemPosition();
        CalendarPreferences.SetColorsMode(this, colorsMode);

        // brightness
        CalendarPreferences.SetActivityBrightnessEnable(this, mBrightnessEnable.isChecked());
        CalendarPreferences.SetActivityBrightnessValue(this, (float)mBrightnessValue.getProgress() / ProgressScale);

        //
        CalendarPreferences.SetActivityRealEventWidth(this, mRealEventWidthCheckBox.isChecked());

        // refresh widget to update click intent
        // (this is probably avoidable if we give the widget a proxy intent instead)
        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(this);
        int[] ids = appWidgetManager.getAppWidgetIds(new ComponentName(this, CalendarWidget.class));
        for(int id : ids)
            updateAppWidget(this, appWidgetManager, id);

        onBackPressed();
    }

    Spinner mWidgetClickActionSpinner;
    Spinner mColorsSpinner;

    CheckBox mBrightnessEnable;
    SeekBar mBrightnessValue;
    CheckBox mRealEventWidthCheckBox;

    void OnBrightnessEnableChanged(View view)
    {
        boolean checked = mBrightnessEnable.isChecked();

        mBrightnessValue.setEnabled(checked);

        if (!checked)
            SetBrightness(NoBrightness);
        else
            OnBrightnessValueChanged();
    }

    void OnBrightnessValueChanged()
    {
        float brightness = (float)mBrightnessValue.getProgress() / ProgressScale;
        SetBrightness(brightness);
    }

    void SetBrightness(float brightness)
    {
        WindowManager.LayoutParams params = getWindow().getAttributes();
        params.screenBrightness = brightness;
        getWindow().setAttributes(params);
    }
}