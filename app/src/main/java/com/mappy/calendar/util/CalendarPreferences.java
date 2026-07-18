package com.mappy.calendar.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.mappy.calendar.common.Preferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// hide property keys/accessors in derived class to keep the baseclass clean
// by exposing getters we can have consistent default values across multiple callers
public class CalendarPreferences extends Preferences
{
    // click action
    private static final String KEY_WIDGET_CLICK_ACTION = "WIDGET_CLICK_ACTION";
    public static int GetWidgetClickAction(Context context)
    {
        return GetInt(context, CalendarPreferences.KEY_WIDGET_CLICK_ACTION, 0);
    }
    public static void SetWidgetClickAction(Context context, int action)
    {
        SetInt(context, CalendarPreferences.KEY_WIDGET_CLICK_ACTION, action);
    }
    // see string-array: prefs_widget_click_action_entries
    public enum WidgetClickAction
    {
        ApplicationWeekView,
        GoogleCalendar,
        ApplicationMonthView, // yup, the order is weird :S
    };

    // always choose accounts
    private static final String KEY_GMS_REFRESH_ALWAYS_CHOOSE_ACCOUNTS = "ALWAYS_CHOOSE_ACCOUNT";
    public static boolean GetAlwaysChooseAccountsDefault(Context context)
    {
        return GetBool(context, KEY_GMS_REFRESH_ALWAYS_CHOOSE_ACCOUNTS, false);
    }
    public static void SetAlwaysChooseAccountsDefault(Context context, boolean value)
    {
        SetBool(context, KEY_GMS_REFRESH_ALWAYS_CHOOSE_ACCOUNTS, value);
    }

    // disabled calendars
    private static final String KEY_DISABLED_CALENDARS = "DISABLED_CALENDARS";
    static public List<String> GetDisabledCalendars(Context context)
    {
        List<String> disabledCalendars = new ArrayList<>();
        try
        {
            Set<String> set = Get(context).getStringSet(KEY_DISABLED_CALENDARS, null);
            if (set != null)
                disabledCalendars = new ArrayList<>(set);
        }
        catch(Exception e)
        {
            Log.d(TAG, "Exception reading " + KEY_DISABLED_CALENDARS + ": " + e.toString());
        }
        return disabledCalendars;
    }
    static public void SetDisabledCalendars(Context context, List<String> disabledCalendars)
    {
        SharedPreferences.Editor editor = Preferences.Get(context).edit();
        editor.remove(KEY_DISABLED_CALENDARS);
        editor.putStringSet(KEY_DISABLED_CALENDARS, new HashSet<>(disabledCalendars));
        editor.apply();
    }

    // colors mode
    private static final String KEY_COLORS_MODE = "COLORS_MODE";
    public static int GetColorsMode(Context context) {
        return GetInt(context, KEY_COLORS_MODE, 0);
    }
    public static void SetColorsMode(Context context, int mode) {
        SetInt(context, KEY_COLORS_MODE, mode);
    }

    // brightness things
    private static final String KEY_ACTIVITY_BRIGHTNESS_ENABLED = "ACTIVITY_BRIGHTNESS_ENABLE";
    public static boolean GetActivityBrightnessEnable(Context context)
    {
        return GetBool(context, KEY_ACTIVITY_BRIGHTNESS_ENABLED, false);
    }
    public static void SetActivityBrightnessEnable(Context context, boolean value)
    {
        SetBool(context, KEY_ACTIVITY_BRIGHTNESS_ENABLED, value);
    }
    private static final String KEY_ACTIVITY_BRIGHTNESS_VALUE = "ACTIVITY_BRIGHTNESS_FLOAT";
    public static float GetActivityBrightnessValue(Context context)
    {
        return GetFloat(context, KEY_ACTIVITY_BRIGHTNESS_VALUE, 1.0f);
    }
    public static void SetActivityBrightnessValue(Context context, float value)
    {
        SetFloat(context, KEY_ACTIVITY_BRIGHTNESS_VALUE, value);
    }

    //
    private static final String KEY_ACTIVITY_REAL_EVENT_WIDTH = "ACTIVITY_REAL_EVENT_WIDTH";
    public static boolean GetActivityRealEventWidth(Context context)
    {
        return GetBool(context, KEY_ACTIVITY_REAL_EVENT_WIDTH, true);
    }
    public static void SetActivityRealEventWidth(Context context, boolean value)
    {
        SetBool(context, KEY_ACTIVITY_REAL_EVENT_WIDTH, value);
    }

}
