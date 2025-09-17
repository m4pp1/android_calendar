package com.mappy.widgets.common;

import android.content.Context;
import android.content.SharedPreferences;

import com.mappy.widgets.R;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class Preferences
{
    public static SharedPreferences Get(Context context)
    {
        String key = context.getString(R.string.prefs_name);
        return context.getSharedPreferences(key, Context.MODE_PRIVATE);
    }

    static public boolean GetBool(Context context, String key, boolean defaultValue)
    {
        return Get(context).getBoolean(key, defaultValue);
    }

    static public void SetBool(Context context, String key, boolean newValue)
    {
        SharedPreferences.Editor editor = Preferences.Get(context).edit();
        editor.putBoolean(key, newValue);
        editor.apply();
    }

    static public String GetString(Context context, String key, String defaultValue)
    {
        return Get(context).getString(key, defaultValue);
    }

    static public void SetString(Context context, String key, String newValue)
    {
        SharedPreferences.Editor editor = Preferences.Get(context).edit();
        editor.putString(key, newValue);
        editor.apply();
    }

    static public int GetInt(Context context, String key, int defaultValue)
    {
        return Get(context).getInt(key, defaultValue);
    }

    static public void SetInt(Context context, String key, int newValue)
    {
        SharedPreferences.Editor editor = Preferences.Get(context).edit();
        editor.putInt(key, newValue);
        editor.apply();
    }

    public static String KEY_WIDGET_CLICK_ACTION = "WIDGET_CLICK_ACTION";
    // see string-array: prefs_widget_click_action_entries
    public enum WidgetClickAction
    {
        ApplicationWeekView,
        GoogleCalendar,
    };
    public static String KEY_DISABLED_CALENDARS = "DISABLED_CALENDARS";
    public static String DISABLED_CALENDAR_DELIMITER = ",";

    static public List<String> GetDisabledCalendars(Context context)
    {
        String disabledCalendarsTokenised = GetString(context, Preferences.KEY_DISABLED_CALENDARS, "");
        List<String> disabledCalendars;
        if (disabledCalendarsTokenised.isEmpty())
            disabledCalendars = new ArrayList<>();
        else
            disabledCalendars = Arrays.asList(disabledCalendarsTokenised.split(Preferences.DISABLED_CALENDAR_DELIMITER));
        return disabledCalendars;
    }

    static public void SetDisabledCalendars(Context context, List<String> disabledCalendars)
    {
        String disabledCalendarsTokenised = String.join(Preferences.DISABLED_CALENDAR_DELIMITER, disabledCalendars);
        Preferences.SetString(context, Preferences.KEY_DISABLED_CALENDARS, disabledCalendarsTokenised);
    }
}
