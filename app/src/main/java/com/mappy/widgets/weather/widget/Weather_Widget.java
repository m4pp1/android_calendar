package com.mappy.widgets.weather.widget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.os.StrictMode;
import android.util.Log;

import com.mappy.widgets.R;

import java.io.File;
import java.util.Dictionary;
import java.util.HashMap;
import java.util.Map;

public class Weather_Widget
    extends AppWidgetProvider
{
    private static final String TAG = "Weather";
    public static int Layout = R.layout.weather_main;

    static class Leecher implements WeatherIcons.Callback
    {
        Context mContext;
        long mID;

        public Leecher(Context context)
        {
            Log.d(TAG, "Leecher ctor");

            // apparently extreme evil
            StrictMode.ThreadPolicy policy = new StrictMode
                    .ThreadPolicy.Builder().permitAll().build();
            StrictMode.setThreadPolicy(policy);

            new WeatherIcons(context, this);
        }

        // WeatherIcons.Callback
        public void Completed(HashMap<WeatherIcons.Key, WeatherIcons.Condition> conditions)
        {
            for(Map.Entry<WeatherIcons.Key, WeatherIcons.Condition> entry : conditions.entrySet())
            {
                Log.d(TAG,
                        "[" + entry.getKey().mCode + "," + entry.getKey().mNight + "] = " +
                        "{" + entry.getValue().mText + "," + entry.getValue().mFilename);
            }

            //String packageName = context.getPackageName();
            //RemoteViews mMainView = new RemoteViews(packageName, R.layout.weather_main);
            //mMainView.removeAllViews(R.id.weather_main); // afaics this prevents duplicate adds
        }
    };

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

    public static void updateAppWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId)
    {
        Log.d(TAG, "weather updateAppWidget");

        new Leecher(context);
    }
}
