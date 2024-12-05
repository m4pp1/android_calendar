package com.mappy.calendar.widget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.util.Log;
import android.widget.RemoteViews;

import com.mappy.calendar.R;

public class Weather_Widget
    extends AppWidgetProvider
{
    private static final String TAG = MainWidget.class.getName();
    public static int Layout = R.layout.weather_main;

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds)
    {
        // There may be multiple widgets active, so update all of them
        for (int appWidgetId : appWidgetIds)
        {
            AppWidgetProviderInfo info = appWidgetManager.getAppWidgetInfo(appWidgetId);
            if (info.initialLayout == Layout)
            {
                Log.d(TAG, "WeatherWidget.onUpdate" + Integer.toString(appWidgetId));
                updateAppWidget(context, appWidgetManager, appWidgetId);
            }

            Weather_Widget.updateAppWidget(context, appWidgetManager, appWidgetId);
        }
    }

    static void updateAppWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId)
    {
        Log.d(TAG, "weather updateAppWidget");

        //String packageName = context.getPackageName();
        //RemoteViews mMainView = new RemoteViews(packageName, R.layout.weather_main);
        //mMainView.removeAllViews(R.id.weather_main); // afaics this prevents duplicate adds
    }
}
