package com.mappy.widgets.weather.forecast;

import android.os.Handler;
import android.os.Looper;

import java.util.LinkedList;

public class Queue extends Thread
{
    //
    // public
    //

    public static void Enqueue(Query.Data data)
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

    java.util.Queue<Query.Data> mQueue = new LinkedList<>();
    boolean mWaitingOnMainThread = false;
    final Object mMutex = new Object();

    Queue()
    {
        start();
    }

    void _Enqueue(Query.Data data)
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
        Query.Data data;
        synchronized(mMutex)
        {
            if (mWaitingOnMainThread)
                return;

            data = mQueue.poll();
        }

        if (data != null)
        {
            Query query = new Query(data);
            data.mRecords = query.Run();

            synchronized(mQueue)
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

    void CallbackOnMainThread(Query.Data data)
    {
        synchronized(mMutex)
        {
            data.mCallback.ForecastComplete(data.mRecords);
            mWaitingOnMainThread = false;
        }
    }
}
