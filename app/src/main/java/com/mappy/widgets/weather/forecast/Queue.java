package com.mappy.widgets.weather.forecast;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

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

    static Queue mInstance = new Queue();

    //
    // private
    //

    java.util.Queue<Data> mQueue = new LinkedList<>();
    boolean mWaitingOnMainThread = false;
    final Object mMutex = new Object();

    Queue()
    {
        start();
    }

    void _Enqueue(Data data)
    {
        synchronized (mMutex)
        {
            mQueue.add(data);
        }
    }

    @Override
    public void run()
    {
        while(true)
        {
            Service();

            try
            {
                Thread.sleep(500);
            }
            catch(Exception e)
            {
                e.printStackTrace();
            }
        }
    }

    void Service()
    {
        Data data;
        synchronized(mMutex)
        {
            if (mWaitingOnMainThread)
                return;

            data = mQueue.poll();
        }

        if (data != null)
        {
            data.mRecords = Query.Run(
                data.mContext,
                data.mLat,
                data.mLon
            );

            synchronized(mMutex)
            {
                mWaitingOnMainThread = true;

                Handler handler = new Handler(Looper.getMainLooper());
                handler.post(() ->
                {
                    CallbackOnMainThread(data);
                });
            }
        }
    }

    void CallbackOnMainThread(Data data)
    {
        synchronized(mMutex)
        {
            data.mCallback.ForecastComplete(data.mRecords);
            mWaitingOnMainThread = false;
        }
    }
}
