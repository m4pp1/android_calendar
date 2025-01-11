package com.mappy.widgets.common;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Debug;

import com.mappy.widgets.calendar.widget.CalendarWidget;
import com.mappy.widgets.weather.forecast.Cache;
import com.mappy.widgets.weather.widget.WeatherWidget;

public class Resurrector
{
    static public void ResurrectWidgets(Context context)
    {
        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);

        ResurrectCalendar(context, appWidgetManager);
        ResurrectWeather(context, appWidgetManager);
    }

    static void ResurrectCalendar(Context context, AppWidgetManager appWidgetManager)
    {
        int[] ids = appWidgetManager.getAppWidgetIds(new ComponentName(context, CalendarWidget.class));
        for(int id : ids)
            CalendarWidget.updateAppWidget(context, appWidgetManager, id);
    }

    static void ResurrectWeather(Context context, AppWidgetManager appWidgetManager)
    {
        int[] ids = appWidgetManager.getAppWidgetIds(new ComponentName(context, WeatherWidget.class));
        for(int id : ids)
        {
            // given we're in the resurrector, if the debugger is attached, this is very likely a debugger load
            // so it's probably helpful to restart our WorkManager Workers
            if (Debug.isDebuggerConnected())
                Cache.DebugQueueWidgetReplace(id);

            WeatherWidget.updateAppWidget(context, appWidgetManager, id);
        }
    }
}
