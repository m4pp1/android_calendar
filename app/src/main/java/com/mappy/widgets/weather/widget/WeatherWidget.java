package com.mappy.widgets.weather.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.StrictMode;
import android.view.View;
import android.widget.RemoteViews;

import com.mappy.widgets.R;
import com.mappy.widgets.common.Alarm;
import com.mappy.widgets.common.FLogger;
import com.mappy.widgets.weather.activity.Configure;
import com.mappy.widgets.weather.forecast.Cache;
import com.mappy.widgets.weather.forecast.Record;
import com.mappy.widgets.weather.forecast.Query;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;

public class WeatherWidget
    extends AppWidgetProvider
{
    private static final String TAG = "Weather.Widget";

    public static Alarm.Config AlarmConfig = new Alarm.Config(WeatherWidget.class, "REFRESH_WIDGET", 60);
    public static int Layout = R.layout.weather_main;
    private static boolean UseSVG = true;
    private static boolean UseCache = true;

    static class Leecher implements
        WeatherIcons.Callback,
        Location.Callback,
        Query.Callback
    {
        Context mContext;
        AppWidgetManager mAppWidgetManager;
        int mID;
        Cache mCache;

        RemoteViews mMainView;
        static int MaxDays = 8; // TODO: these are not 'days', they are records
        RemoteViews mDayViews[] = new RemoteViews[MaxDays];

        Record[] mRecords;

        public Leecher(Context context, AppWidgetManager appWidgetManager, int id, Cache cache)
        {
            FLogger.Log(TAG, "Leecher ctor");

            mContext = context;
            mAppWidgetManager = appWidgetManager;
            mID = id;
            mCache = cache;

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

            // SetClickIntent()
            Intent intent = new Intent(context, Configure.class);
            intent.putExtra("widgetId", id);
            PendingIntent pendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT);
            mMainView.setOnClickPendingIntent(R.id.widget_layout, pendingIntent);

            // apparently extreme evil
            StrictMode.ThreadPolicy policy = new StrictMode
                    .ThreadPolicy.Builder().permitAll().build();
            StrictMode.setThreadPolicy(policy);

            if (UseCache)
            {
                // synchronously last good data
                Record[] records = mCache.GetCachedRecords();

                // if we need to fetch, setup callback data and start a Request
                if (mCache.NeedsForecast())
                    mCache.Request(new WidgetQueryCallback(context, appWidgetManager, id, cache));

                // continue with our setup
                ForecastComplete(records);
            }
            else
                new Location(mContext, this);
        }

        // Location.Callback
        public void OnLocation(float lat, float lon, boolean legit)
        {
            FLogger.Log(TAG, "Got location Lat:" + lat + " Lon:" + lon + " legit:" + legit);

            new Query(mContext, this, lat, lon, legit).execute();
        }

        // WeatherForecast.Callback
        public void ForecastComplete(Record[] records)
        {
            FLogger.Log(TAG, "Got forecast");

            mRecords = records;
            new WeatherIcons(mContext, UseSVG, this).execute();
        }

        // WeatherIcons.Callback
        public void Completed(HashMap<WeatherIcons.Key, WeatherIcons.Condition> conditions)
        {
            FLogger.Log(TAG, "Got icons");

            int index = 0;
            //for(Map.Entry<WeatherIcons.Key, WeatherIcons.Condition> entry : conditions.entrySet())
            {
                /*FLogger.Log(TAG,
                        "[" + entry.getKey().mCode + "," + entry.getKey().mNight + "] = " +
                        "{" + entry.getValue().mText + "," + entry.getValue().mFilename);*/

                /*if (index < MaxDays)
                {
                    RemoteViews view = mDayViews[index++];

                    view.setTextViewText(R.id.rep_time, "00:00");
                    view.setImageViewBitmap(R.id.rep_icon, entry.getValue().mBitmap);
                }*/
            }

            Calendar calendarNow = Calendar.getInstance();
            calendarNow.set(Calendar.MINUTE, 0);
            calendarNow.set(Calendar.SECOND, 0);
            calendarNow.set(Calendar.MILLISECOND, 0);

            boolean gotData = (mRecords != null && conditions != null);
            if (gotData == false)
            {
                FLogger.Log(TAG, "Error: mRecords:" + (mRecords != null) + " conditions:" + (conditions != null));
            }

            SimpleDateFormat shortDateFormat = new SimpleDateFormat("HH:mm");
            for(int dayIndex = 0; dayIndex < MaxDays; ++dayIndex)
            {
                RemoteViews view = mDayViews[dayIndex];

                Date dateNow = new Date();
                dateNow.setTime(calendarNow.getTimeInMillis());
                String shortTime = shortDateFormat.format(dateNow);
                view.setTextViewText(R.id.rep_time, shortTime);

                Record record = gotData ? GetRecordForDate(dateNow, mRecords) : null;
                if (record != null)
                {
                    view.setTextViewText(R.id.rep_rain, Integer.toString(record.mRainChance) + "%");
                    view.setTextViewText(R.id.rep_temp, Integer.toString((int)record.mTempActual) + "C");

                    boolean day = record.IsDay();

                    WeatherIcons.Key key = new WeatherIcons.Key(record.mWMOCode, !day);
                    WeatherIcons.Condition condition = conditions.get(key);
                    if (UseSVG)
                    {
                        view.setImageViewResource(R.id.rep_icon_svg, condition.mResource);
                        view.setViewVisibility(R.id.rep_icon_svg, View.VISIBLE);
                        view.setViewVisibility(R.id.rep_icon_bitmap, View.GONE);
                    }
                    else if (condition != null && condition.mBitmap != null)
                    {
                        view.setImageViewBitmap(R.id.rep_icon_bitmap, condition.mBitmap);
                        view.setViewVisibility(R.id.rep_icon_bitmap, View.VISIBLE);
                        view.setViewVisibility(R.id.rep_icon_svg, View.GONE);
                    }
                }
                else
                {
                    view.setImageViewResource(R.id.rep_icon_svg, android.R.drawable.ic_delete); // TODO: breaks spacing if some are missing
                    view.setViewVisibility(R.id.rep_icon_svg, View.VISIBLE);
                    view.setViewVisibility(R.id.rep_icon_bitmap, View.GONE);

                    view.setTextViewText(R.id.rep_rain, "0%");
                    view.setTextViewText(R.id.rep_temp, "0C");
                }

                calendarNow.add(Calendar.HOUR_OF_DAY, 1);
            }

            FLogger.Log(TAG, "Trigger Android update");
            mAppWidgetManager.updateAppWidget(mID, mMainView);

            // Primarily for debugging: ensure timer is set up
            // (ideally we'd have done this on reconfigure, but we'd need to queue until after update)
            Alarm.set(mContext, AlarmConfig, null,true);
        }

        Record GetRecordForDate(Date date, Record[] records)
        {
            for(Record record : mRecords)
                if (record.mDate.equals(date))
                    return record;

            return null;
        }
    };

    public static HashMap<Integer, Cache> mCache = new HashMap<Integer, Cache>();

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds)
    {
        // There may be multiple widgets active, so update all of them
        for (int appWidgetId : appWidgetIds)
        {
            AppWidgetProviderInfo info = appWidgetManager.getAppWidgetInfo(appWidgetId);
            if (info.initialLayout == Layout)
            {
                FLogger.Log(TAG, "WeatherWidget.onUpdate " + Integer.toString(appWidgetId));
                updateAppWidget(context, appWidgetManager, appWidgetId);
            }
        }
    }

    public static void updateAppWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId)
    {
        FLogger.Init(context); // TODO: move me to some common activity
        FLogger.Log(TAG, "weather updateAppWidget");

        Cache cache = null;

        if (UseCache)
        {
            cache = mCache.get(appWidgetId);
            if (cache == null)
            {
                cache = new Cache(context, appWidgetId);
                mCache.put(appWidgetId, cache);
            }
        }

        new Leecher(context, appWidgetManager, appWidgetId, cache);
    }

    @Override
    public void onEnabled(Context context)
    {
        // Enter relevant functionality for when the first widget is created
        FLogger.Log(TAG, "onEnabled");
        Alarm.set(context, AlarmConfig, null, false);
    }

    @Override
    public void onDisabled(Context context)
    {
        // Enter relevant functionality for when the last widget is disabled
        FLogger.Log(TAG, "onDisabled");
        Alarm.cancel(context, AlarmConfig);

        mCache.clear(); // TODO: ideally we'd remove each one as we went
    }

    @Override
    public void onReceive(Context context, Intent intent)
    {
        super.onReceive(context, intent);

        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
        int[] widgetIds = appWidgetManager.getAppWidgetIds(new ComponentName(context, WeatherWidget.class));
        String action = intent.getAction();
        boolean update = false;

        switch(action)
        {
            case Intent.ACTION_DATE_CHANGED:
            case Intent.ACTION_TIME_CHANGED:
            case Intent.ACTION_TIMEZONE_CHANGED:
            case Intent.ACTION_BOOT_COMPLETED: // Alarm.set() call is in widget update
                update = true;
                break;
        }

        if (action.equals(AlarmConfig.mActionName))
            update = true;

        for(int widgetId : widgetIds)
        {
            Cache cache = mCache.get(widgetId);
            if (cache != null && cache.IsActionFor(action))
            {
                FLogger.Log(TAG, "onReceive " + action + " for id " + widgetId);
                cache.Request(new WidgetQueryCallback(context, appWidgetManager, widgetId, cache));
            }
        }

        if (update)
        {
            for(int widgetId : widgetIds)
            {
                FLogger.Log(TAG, "onReceive " + action + " for id " + widgetId);
                updateAppWidget(context, appWidgetManager, widgetId);
            }
        }
    }

    public static void RecreateCacheForWidgetId(Context context, int appWidgetId)
    {
        FLogger.Log(TAG, "RecreateCacheForWidgetId " + appWidgetId);

        // remove old cache entry for widget, since it likely points at the wrong data anyway
        mCache.remove(appWidgetId);

        // trigger an update on the widget,
        // which will cause it to recreate its repaint the widget (and add the cache in the process)
        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
        updateAppWidget(context, appWidgetManager, appWidgetId);
    }

    // Helper class, so Forecast callbacks can update the cache and the widget in one go
    // (rather than having the cache send a widget update, which involves a delay)
    static class WidgetQueryCallback implements Query.Callback
    {
        WidgetQueryCallback(Context context, AppWidgetManager widgetManager, int widgetId, Cache cache)
        {
            mContext = context;
            mAppWidgetManager = widgetManager;
            mWidgetId = widgetId;
            mCache = cache;
        }

        @Override
        public void ForecastComplete(Record[] records)
        {
            mCache.ForecastComplete(records);
            updateAppWidget(mContext, mAppWidgetManager, mWidgetId);
        }

        Context mContext;
        AppWidgetManager mAppWidgetManager;
        int mWidgetId;
        Cache mCache;
    }

}
