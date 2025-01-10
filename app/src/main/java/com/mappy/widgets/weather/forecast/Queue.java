package com.mappy.widgets.weather.forecast;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.work.Data;
import androidx.work.ListenableWorker;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import androidx.work.WorkRequest;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.mappy.widgets.common.FLogger;

import java.util.List;
import java.util.UUID;

public class Queue extends Worker
{
    //
    // public
    //

    public interface Callback
    {
        void ForecastComplete(Record[] records);
    };

    public static class Request
    {
        public Request(Context context, Callback callback, float lat, float lon)
        {
            mContext = context;
            mCallback = callback;
            mLat = lat;
            mLon = lon;
        }

        Context mContext;
        Callback mCallback;
        float mLat;
        float mLon;
    }

    public static void Enqueue(Request request)
    {
        Context context = request.mContext;
        String tag = UUID.randomUUID().toString();
        String filename = context.getCacheDir() + "/" + tag;

        Data.Builder builder = new Data.Builder();
        builder.putFloat(KEY_LAT, request.mLat);
        builder.putFloat(KEY_LON, request.mLon);
        builder.putString(KEY_NAME, filename);
        builder.putLong(KEY_TIME, System.currentTimeMillis());

        FLogger.Log(TAG, "Enqueue() " + filename);

        WorkRequest uploadWorkRequest =
            new OneTimeWorkRequest.Builder(Queue.class)
            .setInputData(builder.build())
            .addTag(tag)
            .build();

        WorkManager workManager = WorkManager.getInstance(request.mContext);

        workManager.enqueue(uploadWorkRequest);
        LiveData<List<WorkInfo>> savedWorkInfo = workManager.getWorkInfosByTagLiveData(tag);
        savedWorkInfo.observeForever(new Observer<List<WorkInfo>>()
        {
            @Override
            public void onChanged(List<WorkInfo> workInfos)
            {
                FLogger.Log(TAG, "onchanged() " + filename);

                if (workInfos == null || workInfos.isEmpty())
                    return;

                WorkInfo workInfo = workInfos.get(0);
                if (workInfo.getState().isFinished())
                {
                    LoadResultsAndCallbackOnMainThread(context, filename, request.mCallback);
                }
            }
        });
    }

    //
    // private
    //

    private static final String TAG = "Weather.Forecast.Queue";
    private static final String KEY_LAT = "Lat";
    private static final String KEY_LON = "Lon";
    private static final String KEY_NAME = "Name";
    private static final String KEY_TIME = "Time";

    public Queue(@NonNull Context context,
          @NonNull WorkerParameters params)
    {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork()
    {
        // read inputs
        Data data = getInputData();
        float lat = data.getFloat(KEY_LAT, 0);
        float lon = data.getFloat(KEY_LON, 0);
        String name = data.getString(KEY_NAME);
        long startTime = data.getLong(KEY_TIME, 0);

        FLogger.Log(TAG, "doWork() " + name);

        // download
        ListenableWorker.Result result;
        if (Query.DownloadTo(getApplicationContext(), lat, lon, name))
            result = Result.success();
        else
            result = Result.failure();

        // log
        long time = System.currentTimeMillis() - startTime;
        FLogger.Log(TAG, "Got forecast in " + Long.toString(time) + "ms");

        return result;
    }

    private static void LoadResultsAndCallbackOnMainThread(Context context, String filename, Callback callback)
    {
        FLogger.Log(TAG, "LoadResultsAndCallbackOnMainThread() " + filename);

        // decode results
        Record[] records = Query.LoadRecords(context, filename);

        // fire callback, on main thread
        Handler handler = new Handler(Looper.getMainLooper());
        handler.post(() ->
        {
            callback.ForecastComplete(records);
        });
    }
}
