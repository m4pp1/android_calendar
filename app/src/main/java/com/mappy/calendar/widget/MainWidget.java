package com.mappy.calendar.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.CalendarContract;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RemoteViews;
import android.widget.TextView;

import com.mappy.calendar.common.Day;
import com.mappy.calendar.common.Week;
import com.mappy.calendar.application.R;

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

    // data to keep per id
    private static class WidgetData
        implements Week.Handler
    {
        RemoteViews mMainView;
        RemoteViews mDayViews[] = new RemoteViews[Week.NumDays];
        Week mWeek;
        AppWidgetManager mAppWidgetManager;
        int mAppWidgetId;

        WidgetData(Context context)
        {
            Log.d(TAG, "ctor");

            String packageName = context.getPackageName();
            mMainView = new RemoteViews(packageName, R.layout.widget);
            int parentId = R.id.widget_layout;

            for(int i = 0; i < Week.NumDays; i++)
            {
                RemoteViews dayView = new RemoteViews(packageName, R.layout.day_fragment);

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

                dayView.setTextViewText(R.id.dow, day.mDOW);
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
            mAppWidgetManager.updateAppWidget(mAppWidgetId, mMainView);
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
            // TODO: sooooo, what cleans this up?
            data = new WidgetData(context);
            mWidgetData.put(Integer.valueOf(appWidgetId), data);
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
}

