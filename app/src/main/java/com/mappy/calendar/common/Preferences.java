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
    protected static final String TAG = "Common.Preferences";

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

    static public float GetFloat(Context context, String key, float defaultValue)
    {
        try
        {
            return Get(context).getFloat(key, defaultValue);
        }
        catch (Exception e)
        {
            Log.e(TAG, "GetFloat(" + key + ") failed: " + e.toString());
            return defaultValue;
        }
    }

    static public void SetFloat(Context context, String key, float newValue)
    {
        SharedPreferences.Editor editor = Preferences.Get(context).edit();
        editor.putFloat(key, newValue);
        editor.apply();
    }
}
