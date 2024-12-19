package com.mappy.widgets.weather.forecast;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.Date;

// Cache is designed to ideally stay in memory, but worst case can be fetched from disk
public class Cache implements
    Query.Callback
{
    private static final String TAG = "Weather.Forecast.Cache";

    //
    // public interface
    //

    // TODO: very scrappy, probably the Location should be passed to Request not ctor and we key by it
    public static class Location
    {
        public Location(float lat, float lon)
        {
            mLat = lat;
            mLon = lon;
        }

        public float mLat, mLon;
    }

    public Cache(Context context, Location location)
    {
        mContext = context;
        mLocation = location;

        // TODO: find a way to either encode the location into the filename or use as a key
        mCacheFilename = context.getCacheDir() + "/" + "ForecastCache.txt";

        LoadCache();
    }

    public void Request(Query.Callback callback)
    {
        if (mRecords == null || AreRecordsStale())
            QueryStart(callback);
        else
            callback.ForecastComplete(mRecords);
    }

    // Query.Callback interface
    public void ForecastComplete(Record[] records)
    {
        boolean success = (records != null);
        if (success)
        {
            mRecords = records;
            SaveCache();
        }

        QueryEnd(records);

        // TODO: queue another forecast request
        // - if success: in N hours
        // - if fail: in M minutes (maybe)
    }

    //
    // private interface
    //

    Context mContext;
    Location mLocation;
    String mCacheFilename;

    Record[] mRecords;

    Query.Callback mCallback;
    Query mQuery;

    void LoadCache()
    {
        File logFile = new File(mCacheFilename);
        if (logFile.exists())
        {
            try
            {
                FileInputStream inputStream = new FileInputStream(logFile);
                int size = inputStream.available();
                byte[] buffer = new byte[size];
                inputStream.read(buffer);
                inputStream.close();

                String jsonString = new String(buffer, StandardCharsets.UTF_8);
                JSONObject jsonObject = new JSONObject(jsonString);
                JSONArray jsonArray = jsonObject.getJSONArray("cache");

                if (jsonArray.length() > 0)
                {
                    mRecords = new Record[jsonArray.length()];
                    for(int i = 0; i < jsonArray.length(); ++i)
                    {
                        JSONObject object = jsonArray.getJSONObject(i);
                        Record record = new Record();
                        record.Read(object);
                        mRecords[i] = record;
                    }
                }
            }
            catch(Exception e)
            {
                Log.d(TAG, "Error reading log: " + e);
            }
        }
    }

    void SaveCache()
    {
        JSONArray jsonArray = new JSONArray();
        for(Record record : mRecords)
        {
            JSONObject jsonRecord = new JSONObject();
            record.Write(jsonRecord);

            jsonArray.put(jsonRecord);
        }

        String niceString = null;
        try
        {
            JSONObject jsonMain = new JSONObject();
            jsonMain.put("cache", jsonArray);
            niceString = jsonMain.toString(4);
        }
        catch (JSONException e)
        {
            e.printStackTrace();
        }

        File file = new File(mCacheFilename);
        try
        {
            if (!file.exists())
            {
                file.createNewFile();
            }

            BufferedWriter buf = new BufferedWriter(new FileWriter(file, false));
            buf.append(niceString);
            buf.close();
        }
        catch (IOException e)
        {
            e.printStackTrace();
        }
    }

    void QueryStart(Query.Callback callback)
    {
        if (mCallback != null)
            mCallback.ForecastComplete(null);

        mCallback = callback;
        mQuery = new Query(
            mContext, this,
            mLocation.mLat, mLocation.mLon, false);
    }

    void QueryEnd(Record[] records)
    {
        mCallback.ForecastComplete(records);

        mCallback = null;
        mQuery = null;
    }

    boolean AreRecordsStale()
    {
        if (mRecords != null && mRecords.length >= 1)
        {
            Calendar now = Calendar.getInstance();
            now.add(Calendar.HOUR_OF_DAY, 8);

            Date lastRecord = mRecords[mRecords.length - 1].mDate;
            if (now.before(lastRecord))
            {
                return false;
            }
        }

        return true;
    }
}
