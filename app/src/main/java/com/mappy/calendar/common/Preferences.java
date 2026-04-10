package com.mappy.calendar.common;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.mappy.calendar.R;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class Preferences
{
    private static final String TAG = "Common.Preferences";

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

    //
    public static final String KEY_WIDGET_CLICK_ACTION = "WIDGET_CLICK_ACTION";
    // see string-array: prefs_widget_click_action_entries
    public enum WidgetClickAction
    {
        ApplicationWeekView,
        GoogleCalendar,
    };

    // hiding the key so we can keep the default in one place
    private static final String KEY_GMS_REFRESH_ALWAYS_CHOOSE_ACCOUNTS = "ALWAYS_CHOOSE_ACCOUNT";
    public static boolean GetAlwaysChooseAccountsDefault(Context context)
    {
        return GetBool(context, KEY_GMS_REFRESH_ALWAYS_CHOOSE_ACCOUNTS, false);
    }
    public static void SetAlwaysChooseAccountsDefault(Context context, boolean value)
    {
        SetBool(context, KEY_GMS_REFRESH_ALWAYS_CHOOSE_ACCOUNTS, value);
    }

    //
    private static final String KEY_DISABLED_CALENDARS = "DISABLED_CALENDARS";
    static public List<String> GetDisabledCalendars(Context context)
    {
        List<String> disabledCalendars = new ArrayList<>();
        try
        {
            Set<String> set = Get(context).getStringSet(Preferences.KEY_DISABLED_CALENDARS, null);
            if (set != null)
                disabledCalendars = new ArrayList<>(set);
        }
        catch(Exception e)
        {
            Log.d(TAG, "Exception reading " + Preferences.KEY_DISABLED_CALENDARS + ": " + e.toString());
        }
        return disabledCalendars;
    }
    static public void SetDisabledCalendars(Context context, List<String> disabledCalendars)
    {
        SharedPreferences.Editor editor = Preferences.Get(context).edit();
        editor.remove(Preferences.KEY_DISABLED_CALENDARS);
        editor.putStringSet(Preferences.KEY_DISABLED_CALENDARS, new HashSet<>(disabledCalendars));
        editor.apply();
    }

    private static final String KEY_COLORS_MODE = "COLORS_MODE";
    public static int GetColorsMode(Context context) {
        return GetInt(context, KEY_COLORS_MODE, 0);
    }
    public static void SetColorsMode(Context context, int mode) {
        SetInt(context, KEY_COLORS_MODE, mode);
    }
}
