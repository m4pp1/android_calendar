package com.mappy.widgets.weather.forecast;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LifecycleRegistry;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.work.BackoffPolicy;
import androidx.work.Data;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.ListenableWorker;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.mappy.widgets.common.FLogger;
import com.mappy.widgets.weather.location.LocationData;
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
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.TimeUnit;

// Cache is designed to ideally stay in memory, but worst case can be fetched from disk
public class Cache implements LifecycleOwner, AutoCloseable
{
    private static final String TAG = "Weather.Forecast.Cache";

    //
    // singleton access
    //

    static HashMap<Integer, Cache> mHashMap = new HashMap<Integer, Cache>();
    static List<Integer> mDebugWidgetsRequiringWorkReplace = new ArrayList<>();

    public static void DebugQueueWidgetReplace(int widgetId)
    {
        mDebugWidgetsRequiringWorkReplace.add(widgetId);
    }

    public static Cache Get(Context context, int widgetId, boolean createWorker)
    {
        if (!mHashMap.containsKey(widgetId))
        {
            Cache cache = new Cache(context, widgetId, createWorker);
            mHashMap.put(widgetId, cache);
        }

        return mHashMap.get(widgetId);
    }

    // widget id likely has a new location, so should create a Cache for that location
    public static void Invalidate(Context context, int widgetId)
    {
        Cache cache = mHashMap.get(widgetId);
        cache.close();

        mHashMap.remove(widgetId);
    }

    // gentler version of Invalidate() which just resets the worker (and triggers an update)
    public void RefreshWorker()
    {
        CreateWorker(true, true);
    }

    Cache(Context context, int widgetId, boolean createWorker)
    {
        mContext = context;
        mWidgetId = widgetId;

        mLocation = LocationData.Get(context, widgetId);

        mCacheFilename = context.getCacheDir() + "/" + "ForecastCache_" + mLocation.mName + ".txt";

        LoadCache();

        CreateLifecycle();
        CreateWorker(createWorker, false);
        CreateUpdateWidgetWorker();
    }

    @Override
    public void close()
    {
        FLogger.Log(TAG, "close()");

        DestroyLifecycle();
    }

    //
    // handle management
    //

    List<Callback> mRegisteredCallbacks = new ArrayList<>();

    public interface Callback
    {
        void ForecastComplete(Context context, int handle, Record[] records);
    };

    public void Register(Callback callback)
    {
        if (!mRegisteredCallbacks.contains(callback))
            mRegisteredCallbacks.add(callback);
        // TODO: something about a first call maybe?
    }

    public void Unregister(Callback callback)
    {
        mRegisteredCallbacks.remove(callback);
    }

    void FireCallbacks(Context context, Record[] records)
    {
        for(Callback callback : mRegisteredCallbacks)
        {
            callback.ForecastComplete(context, mWidgetId, records);
        }
    }

    //
    //
    //

    private LifecycleRegistry mLifecycleRegistry;

    void CreateLifecycle()
    {
        Log.d(TAG, "CreateLifecycle()");

        mLifecycleRegistry = new LifecycleRegistry(this);
        mLifecycleRegistry.setCurrentState(Lifecycle.State.STARTED);
    }

    void DestroyLifecycle()
    {
        Log.d(TAG, "DestroyLifecycle()");

        mLifecycleRegistry.setCurrentState(Lifecycle.State.DESTROYED);
    }

    @NonNull
    @Override
    public Lifecycle getLifecycle()
    {
        //Log.d(TAG, "getLifecycle() returning:" + mLifecycleRegistry.getCurrentState() + " observers:" + mLifecycleRegistry.getObserverCount());
        return mLifecycleRegistry;
    }

    //
    // Forecast Worker
    //

    public static class RefreshWorker extends Worker
    {
        public static final String KEY_IN_LAT = "Lat";
        public static final String KEY_IN_LON = "Lon";
        public static final String KEY_IN_NAME = "Name";

        public static final String KEY_OUT_FILENAME = "Time";

        public RefreshWorker(@NonNull Context context, @NonNull WorkerParameters workerParams)
        {
            super(context, workerParams);
        }

        @NonNull
        @Override
        public Result doWork()
        {
            long startTime = System.currentTimeMillis();

            // read inputs
            Data inputData = getInputData();
            float lat = inputData.getFloat(KEY_IN_LAT, 0);
            float lon = inputData.getFloat(KEY_IN_LON, 0);
            String name = inputData.getString(KEY_IN_NAME);

            FLogger.Log(TAG, "doWork() " + name);

            // download
            ListenableWorker.Result result;
            String filename = getApplicationContext().getCacheDir() + "/" + name + ".tmp";
            if (Query.DownloadTo(getApplicationContext(), lat, lon, filename))
            {
                Data.Builder builder = new Data.Builder();
                builder.putString(KEY_OUT_FILENAME, filename);

                /* dummy sleep to test weather.activity.Configure repaint
                try
                {
                    Thread.sleep(5000);
                }
                catch(Exception e)
                {
                    e.printStackTrace();
                }*/

                // - since this is a periodic worker, our observer can't just use isFinished()
                //   this never happens as the moment we return Result.success()
                //   our job state returns to ENQUEUED
                // - instead set progress here,
                //   then use getProgress in the observer instead of isFinished()
                // - see https://stackoverflow.com/questions/51476480/workstatus-observer-always-in-enqueued-state/76920949#76920949
                Data outputData = builder.build();
                setProgressAsync(outputData);
                try
                {
                    Thread.sleep(1000);
                }
                catch(Exception e)
                {
                    e.printStackTrace();
                }
                result = Result.success(outputData);
            }
            else
                result = Result.retry(); // TODO: decide some retry values

            // log
            long time = System.currentTimeMillis() - startTime;
            FLogger.Log(TAG, "Got forecast in " + Long.toString(time) + "ms");

            return result;
        }
    }

    LiveData<List<WorkInfo>> mSavedWorkerInfo;

    private void CreateWorker(boolean createWorker, boolean forceRefresh)
    {
        String tag = "widget_" + mWidgetId; // TODO: should be called 'forecast'

        FLogger.Log(TAG, "CreateWorker " + tag);

        WorkManager workManager = WorkManager.getInstance(mContext);
        if (createWorker)
        {
            Data.Builder builder = new Data.Builder();
            builder.putFloat(RefreshWorker.KEY_IN_LAT, mLocation.mLat);
            builder.putFloat(RefreshWorker.KEY_IN_LON, mLocation.mLon);
            builder.putString(RefreshWorker.KEY_IN_NAME, tag); // mLocation.name would be nice, but it's more important the scratch filename is unique

            PeriodicWorkRequest refreshWorkRequest = new
                PeriodicWorkRequest.Builder(RefreshWorker.class, 1, TimeUnit.HOURS)
                //.setConstraints(new Constraints.Builder().build()) // TODO: some constraints?
                .setInputData(builder.build())
                .addTag(tag)
                .setBackoffCriteria(BackoffPolicy.LINEAR, 15, TimeUnit.MINUTES) // retry after 15 min, then 30 mins later than that retry, etc
                .build();

            ExistingPeriodicWorkPolicy existingPolicy = ExistingPeriodicWorkPolicy.KEEP;
            if (mDebugWidgetsRequiringWorkReplace.contains(mWidgetId) || forceRefresh)
            {
                existingPolicy = ExistingPeriodicWorkPolicy.REPLACE;
                mDebugWidgetsRequiringWorkReplace.remove(Integer.valueOf(mWidgetId)); // remove value, not index
            }
            FLogger.Log(TAG, "CreateWorker with policy " + existingPolicy.toString());

            workManager.enqueueUniquePeriodicWork(tag, existingPolicy, refreshWorkRequest);
        }

        if (mSavedWorkerInfo != null)
            mSavedWorkerInfo.removeObservers(this);

        mSavedWorkerInfo = workManager.getWorkInfosByTagLiveData(tag);
        mSavedWorkerInfo.observe(this, new Observer<List<WorkInfo>>()
        {
            @Override
            public void onChanged(List<WorkInfo> workInfos)
            {
                WorkInfo workInfo = null;
                String status = "no data";
                if (workInfos != null && !workInfos.isEmpty())
                {
                    workInfo = workInfos.get(0);
                    status = workInfo.toString();
                }
                FLogger.Log(TAG, "forecast onchanged():" + tag + " status:" + status);

                if (workInfo != null)
                {
                    String filename = workInfo.getProgress().getString(RefreshWorker.KEY_OUT_FILENAME);
                    if (filename != null)
                        LoadResultsAndCallbackOnMainThread(mContext, filename, mWidgetId);
                }
            }
        });
    }

    void LoadResultsAndCallbackOnMainThread(Context context, String filename, int widgetId)
    {
        FLogger.Log(TAG, "LoadResultsAndCallbackOnMainThread()  " + filename);

        // decode results
        Record[] records = Query.LoadRecords(context, filename);

        // on the main thread...
        Handler handler = new Handler(Looper.getMainLooper());
        handler.post(() ->
        {
            // if data is valid, update the cache
            // (by doing this on the main thread we avoid having go mutex guard the cache file read/write)
            if (records != null)
            {
                mRecords = records;
                SaveCache();
            }

            // fire all callbacks
            FireCallbacks(context, records);
        });
    }

    public WorkInfo.State GetWorkerState()
    {
        if (mSavedWorkerInfo != null)
        {
            List<WorkInfo> workInfos = mSavedWorkerInfo.getValue();
            if (workInfos != null && !workInfos.isEmpty())
            {
                WorkInfo workInfo = workInfos.get(0);
                return workInfo.getState();
            }
        }

        return null;
    }

    //
    // Widget Update worker
    // - this replaces using updatePeriodMillis in weather_widget_info.xml
    // - repeatedly queue one shot timers to fire at the start of the next hour
    //   advocated in replies here: https://stackoverflow.com/questions/50363541/schedule-a-work-on-a-specific-time-with-workmanager
    //   which link to a google talk: https://youtu.be/n9r5OCb7Qb8?t=1463
    //   where they mention gradual slip becoming an issue
    // - ultimately we probably move the optional periodic forecast logic in here too
    //   and just have a single worker. this reduces the amount of workers we have
    //   and ensures that we never do silly things like: refresh the widget
    //   then fetch the forecast immediately after
    //

    public static class UpdateWidgetWorker extends Worker
    {
        public UpdateWidgetWorker(@NonNull Context context, @NonNull WorkerParameters workerParams)
        {
            super(context, workerParams);
        }

        @NonNull
        @Override
        public Result doWork()
        {
            // possibly we could do the Leecher work here,
            // but really the only purpose of this worker is to get an 'on the hour hook'
            return Result.success();
        }
    }

    void CreateUpdateWidgetWorker()
    {
        Data.Builder builder = new Data.Builder();
        String tag = "widget_update_" + mWidgetId;

        Calendar startOfNextHour = Calendar.getInstance();
        startOfNextHour.add(Calendar.HOUR_OF_DAY, 1);
        startOfNextHour.set(Calendar.MINUTE, 0);
        startOfNextHour.set(Calendar.SECOND, 0);
        startOfNextHour.set(Calendar.MILLISECOND, 0);

        Calendar now = Calendar.getInstance();
        long delayMs = startOfNextHour.getTimeInMillis() - now.getTimeInMillis();

        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm");
        Date nowDate = new Date(now.getTimeInMillis());
        Date startOfNextHourDate = new Date(startOfNextHour.getTimeInMillis());
        FLogger.Log(TAG, "UpdateWidgetWorker create"
            + " now:" + dateFormat.format(nowDate)
            + " next:" + dateFormat.format(startOfNextHourDate));

        OneTimeWorkRequest widgetWorkRequest =
            new OneTimeWorkRequest.Builder(Cache.UpdateWidgetWorker.class)
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                //.setConstraints(new Constraints.Builder().build()) // TODO: some constraints?
                .setInputData(builder.build())
                .addTag(tag)
                .build();

        WorkManager workManager = WorkManager.getInstance(mContext);

        // REPLACE seems reasonable, if occasionally redundant
        workManager.enqueueUniqueWork(tag, ExistingWorkPolicy.REPLACE, widgetWorkRequest);

        LiveData<List<WorkInfo>> workerInfo = workManager.getWorkInfosByTagLiveData(tag);
        LifecycleOwner lifecycleOwner = this;
        workerInfo.observe(this, new Observer<List<WorkInfo>>()
        {
            @Override
            public void onChanged(List<WorkInfo> workInfos)
            {
                WorkInfo workInfo = null;
                String status = "no data";
                if (workInfos != null && !workInfos.isEmpty())
                {
                    workInfo = workInfos.get(0);
                    status = workInfo.toString();
                }
                FLogger.Log(TAG, "UpdateWidgetWorker onChanged():" + tag + " status:" + status);

                if (workInfo != null)
                {
                    if (workInfo.getState().isFinished())
                    {
                        UpdateWidgetOnMainThread();

                        // self-destruct this observer, while we still can
                        // we don't want these stacking up
                        workerInfo.removeObservers(lifecycleOwner);
                    }
                }
            }
        });
    }

    void UpdateWidgetOnMainThread()
    {
        FLogger.Log(TAG, "UpdateWidgetWorker worker thread:" + mWidgetId);

        Handler handler = new Handler(Looper.getMainLooper());
        handler.post(() ->
        {
            FLogger.Log(TAG, "UpdateWidgetWorker main thread:" + mWidgetId);

            // widget update
            AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(mContext);
            WeatherWidget.updateAppWidget(mContext, appWidgetManager, mWidgetId);

            // queue next
            CreateUpdateWidgetWorker();
        });
    }

    //
    // main public interface
    //

    public String GetLocationName()
    {
        return mLocation.GetDescription();
    }

    // Widget refresh: return whatever we have cached, and optionally requeue
    public Record[] GetCachedRecords()
    {
        return mRecords;
    }

    public boolean NeedsForecast()
    {
        String status = "";

        if (mRecords == null)
            status = "null records";
        else if (AreRecordsStale())
            status = "stale records";
        else
            return false;

       FLogger.Log(TAG, "NeedsForecast() returned true: " + status);
       return true;
    }

    //
    // private interface
    //

    Context mContext;
    int mWidgetId;
    LocationData mLocation;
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
}
