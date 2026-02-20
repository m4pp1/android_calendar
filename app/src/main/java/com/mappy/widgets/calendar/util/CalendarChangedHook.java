package com.mappy.widgets.calendar.util;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.ArrayList;

public class CalendarChangedHook extends BroadcastReceiver
{
    public interface Callback
    {
        void OnCalendarChanged();
    }

    static ArrayList<Callback> mCallbacks = new ArrayList<>();

    static public void Subscribe(Callback handler)
    {
        mCallbacks.add(handler);
    }

    static public void Unsubscribe(Callback handler)
    {
        mCallbacks.remove(handler);
    }

    // BroadcastReceiver
    @Override
    public void onReceive(Context context, Intent intent)
    {
        for(Callback callback : mCallbacks)
            callback.OnCalendarChanged();
    }
}
