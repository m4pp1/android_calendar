package com.mappy.widgets.weather.forecast;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.mappy.widgets.common.FLogger;

import java.util.LinkedList;

public class Queue extends Thread
{
    //
    // public
    //

    public interface Callback
    {
        void ForecastComplete(Record[] records);
    };

    public static class Data
    {
        public Data(Context context, Callback callback, float lat, float lon)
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
        Record[] mRecords;
    }

    public static void Enqueue(Data data)
    {
        mInstance._Enqueue(data);
    }

    //
    // static
    //

    private static final String TAG = "Weather.Forecast.Queue";
    static Queue mInstance = new Queue();

    //
    // private
    //

    java.util.Queue<Data> mQueue = new LinkedList<>();
    boolean mWaitingOnMainThread = false;

    Queue()
    {
        setName("Queue");
        start();
    }

    void _Enqueue(Data data)
    {
        synchronized (this)
        {
            boolean wasQueueEmpty = mQueue.isEmpty();

            FLogger.Log(TAG, "Enqueue");
            mQueue.add(data);

            // unless we're waiting for the main thread callback to fire (which will also ThreadWake)
            // wake us now
            if (wasQueueEmpty && !mWaitingOnMainThread)
            {
                FLogger.Log(TAG, "Waking");
                notify();
            }
        }
    }

    @Override
    public void run()
    {
        while(true)
        {
            FLogger.Log(TAG, "Tick");

            // wait and extract
            Data data;
            synchronized(this)
            {
                try
                {
                    if (mQueue.isEmpty() || mWaitingOnMainThread)
                    {
                        FLogger.Log(TAG, "Wait: " + (mWaitingOnMainThread ? "main thread" : "queue"));
                        wait();
                    }
                }
                catch(Exception e)
                {
                    e.printStackTrace();
                }

                FLogger.Log(TAG, "Poll");
                assert(!mWaitingOnMainThread);
                data = mQueue.poll();
            }

            if (data != null)
            {
                FLogger.Log(TAG, "Process");

                // do work (should not be within a lock, we don't want to block the main thread)
                data.mRecords = Query.Run(
                        data.mContext,
                        data.mLat,
                        data.mLon
                );

                // setup main thread work
                synchronized(this)
                {
                    FLogger.Log(TAG, "Queue for main thread");

                    mWaitingOnMainThread = true;

                    Handler handler = new Handler(Looper.getMainLooper());
                    handler.post(() ->
                    {
                        CallbackOnMainThread(data);
                    });
                }
            }
        }
    }

    void CallbackOnMainThread(Data data)
    {
        synchronized(this)
        {
            FLogger.Log(TAG, "Firing callback");

            data.mCallback.ForecastComplete(data.mRecords);
            mWaitingOnMainThread = false;

            // wake us, to see if there is any more work to do
            FLogger.Log(TAG, "Wake");
            notify();
        }
    }
}
