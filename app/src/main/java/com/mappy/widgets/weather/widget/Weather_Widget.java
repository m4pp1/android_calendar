package com.mappy.widgets.weather.widget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.os.StrictMode;
import android.util.Log;
import android.widget.RemoteViews;

import com.mappy.widgets.R;
import com.mappy.widgets.calendar.util.Week;
import com.mappy.widgets.calendar.widget.MainWidget;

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
        AppWidgetManager mAppWidgetManager;
        int mID;

        RemoteViews mMainView;
        static int MaxDays = 8;
        RemoteViews mDayViews[] = new RemoteViews[MaxDays];

        public Leecher(Context context, AppWidgetManager appWidgetManager, int id)
        {
            Log.d(TAG, "Leecher ctor");

            mContext = context;
            mAppWidgetManager = appWidgetManager;
            mID = id;

            String packageName = context.getPackageName();
            mMainView = new RemoteViews(packageName, R.layout.widget);
            mMainView.removeAllViews(R.id.widget_layout); // afaics this prevents duplicate adds

            int parentId = R.id.widget_layout;
            for(int i = 0; i < MaxDays; ++i)
            {
                RemoteViews dayView = new RemoteViews(packageName, R.layout.weather_report);
                mMainView.addView(parentId, dayView);
                mDayViews[i] = dayView;
            }

            // apparently extreme evil
            StrictMode.ThreadPolicy policy = new StrictMode
                    .ThreadPolicy.Builder().permitAll().build();
            StrictMode.setThreadPolicy(policy);

            new WeatherIcons(context, this);
        }

        // WeatherIcons.Callback
        public void Completed(HashMap<WeatherIcons.Key, WeatherIcons.Condition> conditions)
        {
            int index = 0;
            for(Map.Entry<WeatherIcons.Key, WeatherIcons.Condition> entry : conditions.entrySet())
            {
                /*Log.d(TAG,
                        "[" + entry.getKey().mCode + "," + entry.getKey().mNight + "] = " +
                        "{" + entry.getValue().mText + "," + entry.getValue().mFilename);*/

                if (index < MaxDays)
                {
                    RemoteViews view = mDayViews[index++];

                    view.setTextViewText(R.id.rep_time, "00:00");
                    view.setImageViewBitmap(R.id.rep_icon, entry.getValue().mBitmap);
                }
            }

            mAppWidgetManager.updateAppWidget(mID, mMainView);
        }
    };

    //static HashMap<Integer, Leecher> mWidgetData = new HashMap<Integer, Leecher>();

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

        new Leecher(context, appWidgetManager, appWidgetId);//mWidgetData.put(appWidgetId, new Leecher(context, appWidgetManager, appWidgetId));
    }
}
