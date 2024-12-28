package com.mappy.widgets.weather.forecast;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mappy.widgets.R;

import java.io.Serializable;
import java.lang.reflect.Type;
import java.util.HashMap;

public class Location implements Serializable
{
    public String mName;
    public float mLat;
    public float mLon;

    public Location(String name, float lat, float lon)
    {
        mName = name;
        mLat = lat;
        mLon = lon;
    }

    public String GetDescription()
    {
        return mName + " (" + mLat + "," + mLon + ")";
    }

    static public Location Get(Context context, int widgetId)
    {
        LoadMap(context);

        Location location = mMap.get(widgetId);

        if (location == null)
        {
            location = new Location("dummy", 50.79f, -1.068f);
        }

        return location;
    }

    static public void Set(Context context, int widgetId, Location location)
    {
        LoadMap(context);
        mMap.put(widgetId, location);
        SaveMap(context);
    }

    //
    //
    //

    static HashMap<Integer, Location> mMap = null;
    private static String MapKey = "WidgetToLocation";

    static void LoadMap(Context context)
    {
        if (mMap == null)
        {
            SharedPreferences prefs = getPrefs(context);
            String jsonString = prefs.getString(MapKey, "");

            mMap = new Gson().fromJson(jsonString, getMapType());

            if (mMap == null)
                mMap = new HashMap<>();
        }
    }

    static void SaveMap(Context context)
    {
        String jsonString = new Gson().toJson(mMap, getMapType());

        SharedPreferences prefs = getPrefs(context);
        SharedPreferences.Editor editor = prefs.edit();
        editor.putString(MapKey, jsonString);
        editor.apply(); // async
    }

    private static Type getMapType()
    {
        return new TypeToken<HashMap<Integer, Location>>() {}.getType();
    }

    private static SharedPreferences getPrefs(Context context)
    {
        String key = context.getString(R.string.prefs_name);
        return context.getSharedPreferences(key, Context.MODE_PRIVATE);
    }
}
