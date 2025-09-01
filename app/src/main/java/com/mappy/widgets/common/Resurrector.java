package com.mappy.widgets.common;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;

import com.mappy.widgets.calendar.widget.CalendarWidget;

public class Resurrector
{
    static public void ResurrectWidgets(Context context)
    {
        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);

        ResurrectCalendar(context, appWidgetManager);
    }

    static void ResurrectCalendar(Context context, AppWidgetManager appWidgetManager)
    {
        int[] ids = appWidgetManager.getAppWidgetIds(new ComponentName(context, CalendarWidget.class));
        for(int id : ids)
            CalendarWidget.updateAppWidget(context, appWidgetManager, id);
    }
}
