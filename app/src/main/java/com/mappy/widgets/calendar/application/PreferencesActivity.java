package com.mappy.widgets.calendar.application;

import static com.mappy.widgets.calendar.widget.CalendarWidget.updateAppWidget;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.Spinner;

import com.mappy.widgets.R;
import com.mappy.widgets.calendar.widget.CalendarWidget;
import com.mappy.widgets.common.Preferences;

public class PreferencesActivity extends AppCompatActivity
{
    private static final String TAG = "Preferences.Activity";

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.prefs);

        Button saveButton = findViewById(R.id.prefs_save_button);
        saveButton.setOnClickListener(view -> SaveSettings());

        int action = Preferences.GetInt(this, Preferences.KEY_WIDGET_CLICK_ACTION, 0);
        mWidgetClickActionSpinner = findViewById(R.id.prefs_widget_action_spinner);
        mWidgetClickActionSpinner.setSelection(action);
    }

    void SaveSettings()
    {
        int widgetOption = mWidgetClickActionSpinner.getSelectedItemPosition();
        Preferences.SetInt(this, Preferences.KEY_WIDGET_CLICK_ACTION, widgetOption);

        // refresh widget to update click intent
        // (this is probably avoidable if we give the widget a proxy intent instead)
        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(this);
        int[] ids = appWidgetManager.getAppWidgetIds(new ComponentName(this, CalendarWidget.class));
        for(int id : ids)
            updateAppWidget(this, appWidgetManager, id);

        onBackPressed();
    }

    Spinner mWidgetClickActionSpinner;
}