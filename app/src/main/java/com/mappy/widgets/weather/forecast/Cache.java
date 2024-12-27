package com.mappy.widgets.weather.forecast;

import android.content.Context;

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
public class Cache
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

    // Widget refresh: return whatever we have cached, and optionally requeue
    public Record[] GetCachedRecords(boolean requeueOnStale)
    {
        if (requeueOnStale)
        {
            String status = "";
            boolean queue = true;

            if (mRecords == null)
                status = "null records";
            else if (AreRecordsStale())
                status = "stale records";
            else if (MissedForecastAlarm())
                status = "missed alarm";
            else if (!Alarm.isSet(mContext, AlarmConfig))
                status = "update alarm"; // generally happens on startup
            else
                queue = false;

            if (queue)
            {
                FLogger.Log(TAG, "GetCachedRecords(): queueing forecast because " + status);
                QueueNextAlarm(NextAlarmTime.FailRetryASAP);
            }
        }

        return mRecords;
    }

    // Forecast refresh: enqueue work
    static public boolean IsActionFor(String action)
    {
        return action.equals(AlarmConfig.mActionName);
    }

    public void Request(Query.Callback callback)
    {
        boolean useCustomCallback = (callback != null);
        FLogger.Log(TAG, "Request: usesCustomCallback=" + useCustomCallback);

        new Query(mContext, callback, mLocation.mLat, mLocation.mLon, false).execute();
    }

    // Query.Callback style-interface, though we don't derive it
    public void ForecastComplete(Record[] records)
    {
        boolean success = (records != null);

        FLogger.Log(TAG, "ForecastComplete: " + (success ? "success" : "failed"));

        if (success)
        {
            mRecords = records;
            SaveCache();
        }

        QueueNextAlarm(success ? NextAlarmTime.Success : NextAlarmTime.FailRetryLater);
    }

    //
    // private interface
    //

    Context mContext;
    Location mLocation;
    String mCacheFilename;

    Record[] mRecords;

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

    enum NextAlarmTime
    {
        FailRetryASAP,
        FailRetryLater,
        Success,
    }

    void QueueNextAlarm(NextAlarmTime nextAlarmTime)
    {
        Calendar next = Calendar.getInstance();

        switch(nextAlarmTime)
        {
            case FailRetryASAP:
                next.add(Calendar.MINUTE, 1);
                break;
            case FailRetryLater:
                next.add(Calendar.MINUTE, 30);
                break;
            case Success:
                next.add(Calendar.HOUR_OF_DAY, 6);
                // TODO: maybe set minute to some random number to avoid synchronising to the hour?
                // (note: since we know hour has increased this can never be in the past)
                break;
        }

        Date date = new Date();
        date.setTime(next.getTimeInMillis());
        FLogger.Log(TAG, "QueueNextAlarm: " + date.toString());

        Alarm.set(mContext, AlarmConfig, next, false);
    }
}
