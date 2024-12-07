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
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Dictionary;
import java.util.HashMap;
import java.util.Map;

public class Weather_Widget
    extends AppWidgetProvider
{
    private static final String TAG = "Weather";
    public static int Layout = R.layout.weather_main;

    static class Leecher implements
        WeatherIcons.Callback,
        WeatherForecast.Callback
    {
        Context mContext;
        AppWidgetManager mAppWidgetManager;
        int mID;

        RemoteViews mMainView;
        static int MaxDays = 8;
        RemoteViews mDayViews[] = new RemoteViews[MaxDays];

        WeatherForecast.Record[] mRecords;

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

            new WeatherForecast(this);
        }

        // WeatherForecast.Callback
        public void ForecastComplete(WeatherForecast.Record[] records)
        {
            mRecords = records;
            new WeatherIcons(mContext, this);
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
            Date now = new Date();
            now.setTime(calendarNow.getTimeInMillis());

            int outIndex = 0;
            for(WeatherForecast.Record record : mRecords)
            {
                String isoTime = record.mTime;
                int t = isoTime.indexOf('T');
                isoTime = isoTime.replace('T', ' ');

                Date date = new Date();

                try
                {
                    SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm");
                    date = format.parse(isoTime);
                }
                catch(Exception e)
                {
                    e.printStackTrace();
                }

                if (date != null && !date.before(now) && outIndex < MaxDays)
                {
                    RemoteViews view = mDayViews[outIndex];
                    String shortTime;
                    if (t >= 0)
                        shortTime = isoTime.substring(t + 1);
                    else
                        shortTime = "?";

                    view.setTextViewText(R.id.rep_time, shortTime);
                    view.setTextViewText(R.id.rep_rain, Integer.toString(record.mPrecipChance) + "%");
                    view.setTextViewText(R.id.rep_temp, Integer.toString(record.mTemp) + "C");

                    Calendar recordCalender = Calendar.getInstance();
                    recordCalender.setTimeInMillis(date.getTime());
                    int hour = recordCalender.get(Calendar.HOUR_OF_DAY);
                    boolean day = (hour >= 8 && hour < 20);

                    WeatherIcons.Key key = new WeatherIcons.Key();
                    key.mCode = record.mWMOCode;
                    key.mNight = !day;
                    WeatherIcons.Condition condition = conditions.get(key);
                    if (condition != null && condition.mBitmap != null)
                        view.setImageViewBitmap(R.id.rep_icon, condition.mBitmap);
                    //view.setTextViewText(R.id.rep_temp, Integer.toString(key.mCode)); // stomp!

                    outIndex++;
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
