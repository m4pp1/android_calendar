package com.mappy.widgets.weather.location;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mappy.widgets.R;

import java.io.Serializable;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.UUID;

public class LocationData implements Serializable
{
    public String mGUID;
    public String mName;
    public float mLat;
    public float mLon;

    public LocationData(String name, float lat, float lon, String guid)
    {
        mGUID = (guid != null) ? guid : UUID.randomUUID().toString();
        mName = name;
        mLat = lat;
        mLon = lon;
    }

    public String GetDescription()
    {
        return mName + " (" + mLat + "," + mLon + ")";
    }

    static public LocationData Get(Context context, int widgetId)
    {
        Load(context);

        if (mMap.containsKey(widgetId))
        {
            String guid = mMap.get(widgetId);

            for(LocationData location : mLocations)
                if (location.mGUID.equals(guid))
                    return location;
        }

        return MountainView;
    }

    static public ArrayList<LocationData> GetMutableLocations(Context context)
    {
        Load(context);

        return mLocations;
    }

    static public void SaveLocations(Context context)
    {
        Save(context);
    }

    static public void Set(Context context, int widgetId, LocationData location)
    {
        Load(context);
        mMap.put(widgetId, location.mGUID);
        Save(context);
    }

    //
    //
    //

    static ArrayList<LocationData> mLocations = null;
    static HashMap<Integer, String> mMap = null;

    private final static String LocationsKey = "Locations";
    private final static String MapKey = "WidgetToLocation";

    private final static LocationData MountainView = new LocationData("MountainView", 37.42f, -122.08f, "INVALID");

    static void Load(Context context)
    {
        if (mMap == null || mLocations == null)
        {
            SharedPreferences prefs = getPrefs(context);
            String locationsJson = prefs.getString(LocationsKey, "");
            mLocations = new Gson().fromJson(locationsJson, getLocationsType());
            if (mLocations == null)
            {
                mLocations = new ArrayList<>();
                mLocations.add(MountainView);
            }

            String mapJson = prefs.getString(MapKey, "");
            mMap = new Gson().fromJson(mapJson, getMapType());
            if (mMap == null)
            {
                mMap = new HashMap<>();
            }
        }
    }

    static void Save(Context context)
    {
        SharedPreferences prefs = getPrefs(context);
        SharedPreferences.Editor editor = prefs.edit();

        String locationsJson = new Gson().toJson(mLocations, getLocationsType());
        editor.putString(LocationsKey, locationsJson);

        String mapJson = new Gson().toJson(mMap, getMapType());
        editor.putString(MapKey, mapJson);

        editor.apply(); // async
    }

    private static Type getLocationsType()
    {
        return new TypeToken<ArrayList<LocationData>>() {}.getType();
    }

    private static Type getMapType()
    {
        return new TypeToken<HashMap<Integer, String>>() {}.getType();
    }

    private static SharedPreferences getPrefs(Context context)
    {
        String key = context.getString(R.string.prefs_name);
        return context.getSharedPreferences(key, Context.MODE_PRIVATE);
    }
}
