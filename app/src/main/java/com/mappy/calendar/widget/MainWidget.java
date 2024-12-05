package com.mappy.calendar.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RemoteViews;
import android.widget.TextView;

import com.mappy.calendar.common.Day;
import com.mappy.calendar.common.Week;
import com.mappy.calendar.R;

import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;

/**
 * Implementation of App Widget functionality.
 */
public class MainWidget
    extends AppWidgetProvider
{
    private static final String TAG = MainWidget.class.getName();

    static class RGB
    {
        RGB(float _r, float _g, float _b)
        {
            r = _r;
            g = _g;
            b = _b;
        }

        public float r, g, b;
    };

    static RGB mRainbow[] =
    {
        new RGB(1.00f, 0.00f, 0.00f), // red
        new RGB(1.00f, 0.50f, 0.00f), // orange
        new RGB(1.00f, 1.00f, 0.00f), // yellow
        new RGB(0.00f, 1.00f, 0.00f), // green
        new RGB(0.00f, 0.00f, 1.00f), // blue
        new RGB(0.29f, 0.00f, 0.50f), // indigo
        new RGB(0.58f, 0.00f, 0.82f), // violet
    };

    // data to keep per id
    private static class WidgetData
        implements Week.Handler
    {
        RemoteViews mMainView;
        RemoteViews mDayViews[] = new RemoteViews[Week.NumDays];
        Week mWeek;
        AppWidgetManager mAppWidgetManager;
        int mAppWidgetId;

        // hack: we seem to need this first time,
        // but multiple calls cause the ui to get re-added (seemingly without a ctor call)
        boolean mFirstUpdate = true;

        WidgetData(Context context)
        {
            Log.d(TAG, "ctor");

            String packageName = context.getPackageName();
            mMainView = new RemoteViews(packageName, R.layout.widget);

            mMainView.removeAllViews(R.id.widget_layout); // afaics this prevents duplicate adds

            int parentId = R.id.widget_layout;

            for(int i = 0; i < Week.NumDays; i++)
            {
                RemoteViews dayView = new RemoteViews(packageName, R.layout.day_fragment);
                dayView.setTextViewText(R.id.dow, "Loading");
                dayView.setTextViewText(R.id.dom, "?");
                dayView.setTextViewText(R.id.event1, "Please");
                dayView.setTextViewText(R.id.event2, "Wait");
                dayView.setTextViewText(R.id.event3, "");
                dayView.setTextViewText(R.id.event4, "");

                mMainView.addView(parentId, dayView);
                mDayViews[i] = dayView;

                if (i != Week.NumDays - 1)
                    mMainView.addView(parentId, new RemoteViews(packageName, R.layout.separator));
            }

            SetClickIntent(context, 0);
        }

        public void CreateWeek(Context context, AppWidgetManager appWidgetManager, int id)
        {
            Log.d(TAG, "CreateWeek");

            mAppWidgetManager = appWidgetManager;
            mAppWidgetId = id;

            mWeek = new Week(context, Week.GetTodayStart(), this);

            // update the click intent from the current time
            SetClickIntent(context, PendingIntent.FLAG_UPDATE_CURRENT);
        }

        public void Process(Day[] days)
        {
            Log.d(TAG, "Process");

            for(int dayIndex = 0; dayIndex < 7; ++dayIndex)
            {
                RemoteViews dayView = mDayViews[dayIndex];
                Day day = days[dayIndex];

                // only android 12 actually does the masking
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S)
                {
                    float lum = 0.3f;
                    int dow = day.mDOW;
                    RGB rgb = mRainbow[dow];
                    int color = Color.rgb(
                            rgb.r * lum,
                            rgb.g * lum,
                            rgb.b * lum); // Color.WHITE

                    dayView.setInt(R.id.header, "setBackgroundColor", color);
                }

                dayView.setTextViewText(R.id.dow, day.mDOWString);
                dayView.setTextViewText(R.id.dom, Integer.toString(day.mDOM));

                int eventIDs[] =
                {
                    R.id.event1,
                    R.id.event2,
                    R.id.event3,
                    R.id.event4,
                };

                for(int rowIndex = 0; rowIndex < Day.NumRows; ++rowIndex)
                {
                    String text = day.mRows[rowIndex];
                    int visiblity = (text != null) ? View.VISIBLE : View.INVISIBLE;

                    dayView.setTextViewText(eventIDs[rowIndex], text);
                    dayView.setViewVisibility(eventIDs[rowIndex], visiblity);
                }
            }

            // Instruct the widget manager to update the widget
            //if (mFirstUpdate) << this initially appeared to avoid duplicate adds
            {
                Log.d(TAG, "Calling updateAppWidget");
                mAppWidgetManager.updateAppWidget(mAppWidgetId, mMainView);
                mFirstUpdate = false;
            }
        }

        void SetClickIntent(Context context, int flags)
        {
            // possibly we could change it so if we don't have calendar permissions
            // this triggers configure behaviour
            Uri.Builder builder = CalendarContract.CONTENT_URI.buildUpon();
            builder.appendPath("time");
            ContentUris.appendId(builder, Calendar.getInstance().getTimeInMillis());

            Intent intent = new Intent(Intent.ACTION_VIEW)
                    .setData(builder.build());
            PendingIntent pendingIntent = PendingIntent.getActivity(context, 1, intent, flags);
            mMainView.setOnClickPendingIntent(R.id.widget_layout, pendingIntent);
        }
    }

    // lookup map
    static HashMap<Integer, WidgetData> mWidgetData = new HashMap<Integer, WidgetData>();

    // updater
    static void updateAppWidget(
            Context context,
            AppWidgetManager appWidgetManager,
            int appWidgetId)
    {
        Log.d(TAG, "updateAppWidget");

        // setup data, if it's not done already
        // TODO: fiddle with update frequency and see what happens here
        WidgetData data = mWidgetData.get(Integer.valueOf(appWidgetId));
        if (data == null)
        {
            Log.d(TAG, "no cached data for" + appWidgetId + ": creating");

            // TODO: sooooo, what cleans this up?
            data = new WidgetData(context);
            mWidgetData.put(Integer.valueOf(appWidgetId), data);
        }
        else
        {
            Log.d(TAG, "found cached data for" + appWidgetId);
        }

        // run create week, this will do some work and ultimately
        // call appWidgetManager.updateAppWidget
        data.CreateWeek(context, appWidgetManager, appWidgetId);

        // TODO: hook up on-click to launch (a) calendar
        // TODO: we need to add a background too
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds)
    {
        // There may be multiple widgets active, so update all of them
        for (int appWidgetId : appWidgetIds)
        {
            updateAppWidget(context, appWidgetManager, appWidgetId);
        }
    }

    @Override
    public void onEnabled(Context context)
    {
        // Enter relevant functionality for when the first widget is created
    }

    @Override
    public void onDisabled(Context context)
    {
        // Enter relevant functionality for when the last widget is disabled
    }


    // message debugs
    private static int[] getActiveWidgetIds(AppWidgetManager appWidgetManager, Context context)
    {
        int[] ids = appWidgetManager.getAppWidgetIds(new ComponentName(context, MainWidget.class));
        return ids;
    }

    @Override
    public void onReceive(Context context, Intent intent)
    {
        super.onReceive(context, intent);

        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
        String action = intent.getAction();

        switch(action)
        {
            case Intent.ACTION_DATE_CHANGED:
            case Intent.ACTION_TIME_CHANGED:
            case Intent.ACTION_TIMEZONE_CHANGED:
                {
                    int[] widgetIds = getActiveWidgetIds(appWidgetManager, context);
                    for(int widgetId : widgetIds)
                    {
                        Log.d(TAG, "date/time/timezone change, updating widget " + widgetId);
                        updateAppWidget(context, appWidgetManager, widgetId);
                    }
                }
                break;
        }

        boolean debug = false;
        if (debug)
        {
            Log.d(TAG, "onReceive " + action);

            int[] ids = getActiveWidgetIds(appWidgetManager, context);
            for (int id : ids) {
                WidgetData data = mWidgetData.get(id);
                boolean ok = (data != null);
                Log.d(TAG, "- " + id + " " + (ok ? "valid" : "null"));
            }
        }
    }

    /*
    // debug to force update when you resize - currently only possibly on my tablet
    public void onAppWidgetOptionsChanged(
        Context context, AppWidgetManager appWidgetManager,
        int appWidgetId, Bundle newOptions)
    {
        Log.d(TAG, "onAppWidgetOptionsChanged " + appWidgetId);
        updateAppWidget(context, appWidgetManager, appWidgetId);
    } */
}
