package com.mappy.widgets.weather.forecast;

import android.content.Context;
import android.os.AsyncTask;
import android.util.Log;

import com.mappy.widgets.common.Alarm;
import com.mappy.widgets.common.FLogger;
import com.mappy.widgets.weather.widget.WeatherWidget;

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
    public static Alarm.Config AlarmConfig = new Alarm.Config(WeatherWidget.class, "REFRESH_FORECAST", 0);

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

    public Cache(Context context, int widgetId)
    {
        mContext = context;

        // TODO: hardcoding lat an lon is obviously bad
        // if we want a cache and we're attempting to read from the device location
        // then we need to either find the nearest known one to match against the cache
        // or simply enforce a (choosable) location per widget id
        mLocation = new Location(50.79f, -1.068f);

        // TODO: find a way to either encode the location into the filename or use as a key
        mCacheFilename = context.getCacheDir() + "/" + "ForecastCache.txt";

        LoadCache();
    }

    public Record[] GetCachedRecords()
    {
        return mRecords;
    }

    public void Request(Query.Callback callback)
    {
        String error = "";
        boolean ok = false;
        if (mRecords == null)
            error = "null records";
        else if (AreRecordsStale())
            error = "stale records";
        else if (MissedForecastAlarm())
            error = "missed alarm";
        else
            ok = true;

        if (!ok)
        {
            FLogger.Log(TAG, "Request: starting query - " + error);
            QueryStart(callback);
        }
        else
        {
            FLogger.Log(TAG, "Request: returning cached data");
            callback.ForecastComplete(mRecords);

            QueueNextAlarm(true, true);
        }
    }

    // Query.Callback interface
    public void ForecastComplete(Record[] records)
    {
        boolean success = (records != null);

        FLogger.Log(TAG, "ForecastComplete: " + (success ? "success" : "failed"));

        if (success)
        {
            mRecords = records;
            SaveCache();
        }

        QueryEnd(records);

        QueueNextAlarm(success, false);
    }

    public boolean IsActionFor(String action)
    {
        return action.equals(AlarmConfig.mActionName);
    }

    public void HandleAction(String action)
    {
        FLogger.Log(TAG, "HandleAction: " + ((mQuery == null) ? "starting query" : "skipping"));

        if (mQuery == null)
            QueryStart(this);
    }

    //
    // private interface
    //

    Context mContext;
    Location mLocation;
    String mCacheFilename;

    Record[] mRecords;

    Query.Callback mCallback;
    AsyncTask mQuery;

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
                int numRecords = jsonArray.length();

                if (numRecords > 0)
                {
                    mRecords = new Record[numRecords];
                    for(int i = 0; i < numRecords; ++i)
                    {
                        JSONObject object = jsonArray.getJSONObject(i);
                        Record record = new Record();
                        record.Read(object);
                        mRecords[i] = record;
                    }
                }

                FLogger.Log(TAG, "LoadCache: read " + numRecords + " records");
            }
            catch(Exception e)
            {
                FLogger.Log(TAG, "LoadCache: exception " + e);
            }
        }
        else
        {
            FLogger.Log(TAG, "LoadCache: none found");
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
                //noinspection ResultOfMethodCallIgnored
                file.createNewFile();
            }

            BufferedWriter buf = new BufferedWriter(new FileWriter(file, false));
            buf.append(niceString);
            buf.close();
        }
        catch (IOException e)
        {
            FLogger.Log(TAG, "SaveCache: exception " + e);
        }
    }

    void QueryStart(Query.Callback callback)
    {
        if (mCallback != null)
            mCallback.ForecastComplete(null);

        mCallback = callback;
        mQuery = new Query(mContext, this, mLocation.mLat, mLocation.mLon, false).execute();
    }

    void QueryEnd(Record[] records)
    {
        if (mCallback != null && mCallback != this)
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

            Date nowDate = new Date();
            nowDate.setTime(now.getTimeInMillis());

            Date lastRecord = mRecords[mRecords.length - 1].mDate;
            if (nowDate.before(lastRecord))
            {
                return false;
            }
        }

        return true;
    }

    // this can happen in a couple of cases
    // - occasional: we get REFRESH_WIDGET and a REFRESH_FORECAST is still pending.
    //   this is kinda fixable by having Request() create a new thread, sleep and return
    // - very rare: the alarm gets missed
    //   since this does happen, it seems simpler to avoid the threading approach
    //   described above and instead just catch it here
    boolean MissedForecastAlarm()
    {
        Calendar now = Calendar.getInstance();
        Calendar forecastAlarmCalendar = Alarm.getNextTime(mContext, AlarmConfig);

        return forecastAlarmCalendar.before(now);
    }

    void QueueNextAlarm(boolean success, boolean ignoreIfAlreadySet)
    {
        if (ignoreIfAlreadySet && Alarm.isSet(mContext, AlarmConfig))
        {
            // we'd skip it anyway, but let's avoid any confusing logging
            FLogger.Log(TAG, "QueueNextAlarm: already set, skipping");
            return;
        }

        Calendar next = Calendar.getInstance();

        if (success)
            next.add(Calendar.HOUR_OF_DAY, 6);
        else
            next.add(Calendar.MINUTE, 30);

        Date date = new Date();
        date.setTime(next.getTimeInMillis());
        FLogger.Log(TAG, "QueueNextAlarm: " + date.toString());

        Alarm.set(mContext, AlarmConfig, next, ignoreIfAlreadySet);
    }
}
