package com.mappy.calendar.widget;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.StrictMode;
import android.provider.CalendarContract;
import android.view.View;
import android.widget.RemoteViews;

import androidx.annotation.DrawableRes;

import com.mappy.calendar.application.CalendarActivity;
import com.mappy.calendar.util.CalendarPreferences;
import com.mappy.calendar.util.Colors;
import com.mappy.calendar.util.Day;
import com.mappy.calendar.util.Event;
import com.mappy.calendar.util.Week;
import com.mappy.calendar.R;
import com.mappy.loglib.FLogger;

import java.util.Calendar;
import java.util.HashMap;
import java.util.List;

/**
 * Implementation of App Widget functionality.
 */
public class CalendarWidget
    extends AppWidgetProvider
{
    private static final String TAG = "Calendar.Widget";
    public static final int Layout = R.layout.widget_week;
    private static final boolean DebugClose = false; // see EventQuery.onLoadComplete()

    // data to keep per id
    private static class WidgetData
        implements Week.Handler
    {
        private String _TAG = "Cal.Widget";
        private String mLogContext;
        private String TAG;
        private void SetTag(String logContext) { mLogContext = logContext; TAG = logContext + " " + _TAG; };

        final Context mContext;
        final RemoteViews mMainView;
        final WidgetDay[] mDayViews = new WidgetDay[Week.DefaultNumDays];

        static class WidgetDay
        {
            final int[] EventIDs = { R.id.event1, R.id.event2, R.id.event3, R.id.event4 };
            final String[] DefaultEventText = { "Please", "Wait", "", "" };
            final int MaxWidth = 24 * 2;

            final RemoteViews mDayView;
            final RemoteViews[] mEventViews = new RemoteViews[EventIDs.length];
            final Bitmap[] mEventBitmaps = new Bitmap[EventIDs.length];

            WidgetDay(String packageName, RemoteViews parentView, int parentLayout)
            {
                mDayView = new RemoteViews(packageName, R.layout.widget_week_day);
                mDayView.setTextViewText(R.id.dow, "Loading");
                mDayView.setTextViewText(R.id.dom, "?");

                for(int i = 0; i < EventIDs.length; ++i)
                {
                    RemoteViews eventView = new RemoteViews(packageName, R.layout.widget_week_day_event);
                    mEventViews[i] = eventView;
                    eventView.setTextViewText(R.id.event, DefaultEventText[i]);

                    // #BITMAP_TODO: if we have to recreate these in Set() anyway, this is pointless
                    Bitmap bitmap = Bitmap.createBitmap(MaxWidth, 1, Bitmap.Config.ARGB_8888);
                    eventView.setImageViewBitmap(R.id.imageView, bitmap);
                    mEventBitmaps[i] = bitmap;

                    mDayView.removeAllViews(EventIDs[i]);
                    mDayView.addView(EventIDs[i], eventView);
                }

                parentView.addView(parentLayout, mDayView);
            }

            public void Set(Context context, Day day)
            {
                @DrawableRes int dowDrawable = Colors.GetDOWDrawable(context, day.mDOW);
                mDayView.setInt(R.id.header, "setBackgroundResource", dowDrawable);
                mDayView.setTextViewText(R.id.dow, day.mDOWString);
                mDayView.setTextViewText(R.id.dom, Integer.toString(day.mDOM));

                Day.Fill dayFill = new Day.Fill();
                for(int rowIndex = 0; rowIndex < Day.NumRows; ++rowIndex)
                {
                    Event event =  day.mRows[rowIndex];

                    RemoteViews eventView = mEventViews[rowIndex];
                    String text = (event != null) ? event.mTitle : "";
                    int visibility = (event != null) ? View.VISIBLE : View.INVISIBLE;
                    eventView.setTextViewText(R.id.event, text);
                    eventView.setViewVisibility(R.id.event, visibility);

                    // #BITMAP_TODO: see elsewhere, i'm also questioning if it's worth storing these at all
                    // unless we re-create the bitmap here, the bitmap in the imageview doesn't get updated, ie.
                    // - if we don't call setImageViewBitmap() it doesn't notice anything has been changed
                    // - if we do call setImageViewBitmap(), it ignores it
                    // so instead the hope is this will mark it for recycling them immediately reuse it
                    if (mEventBitmaps[rowIndex] != null)
                        mEventBitmaps[rowIndex].recycle();
                    mEventBitmaps[rowIndex] = Bitmap.createBitmap(MaxWidth, 1, Bitmap.Config.ARGB_8888);

                    mEventBitmaps[rowIndex].eraseColor(Color.TRANSPARENT);
                    if (event != null)
                    {
                        day.PopulateFill(event, dayFill);
                        FillBitmap(mEventBitmaps[rowIndex], dayFill, event.mColor);
                    }
                    //eventView.setImageViewResource(R.id.imageView, R.drawable.day_border_top_dow1);
                    eventView.setImageViewBitmap(R.id.imageView, mEventBitmaps[rowIndex]);

                    // #BITMAP_TODO: in android 34 at least, you can call .recycle() on the bitmap immediately here.
                    // looking at profiler callstacks with the mWidgetData cache, we can see a bitmap allocated
                    // within setImageViewBitmap() - idk how safe a fix this would be
                }
            }

            void FillBitmap(Bitmap bitmap, Day.Fill fill, int color)
            {
                int l = (int) (fill.mStart * (float)MaxWidth);
                int r = (int) (fill.mEnd   * (float)MaxWidth);

                int colorR = color & 0xff;
                int colorG = (color >> 8) & 0xff;
                int colorB = (color >> 16) & 0xff;
                int colorA = (int)(Day.FillOpacity * (float)0xff);
                color = colorR | (colorG << 8) | (colorB << 16) | (colorA << 24);

                for(int x = l; x < r; ++x)
                    bitmap.setPixel(x, 0, color);
            }
        };

        AppWidgetManager mAppWidgetManager;
        int mAppWidgetId;
        boolean mBusy;
        boolean mHasValidData = false;

        WidgetData(Context context, String logContext)
        {
            SetTag(logContext);

            FLogger.Log(TAG, "ctor");
            mContext = context;

            String packageName = context.getPackageName();
            mMainView = new RemoteViews(packageName, R.layout.widget);

            mMainView.removeAllViews(R.id.widget_layout); // afaics this prevents duplicate adds

            int parentId = R.id.widget_layout;

            for(int i = 0; i < Week.DefaultNumDays; i++)
            {
                mDayViews[i] = new WidgetDay(packageName, mMainView, parentId);

                /*if (i != Week.NumDays - 1)
                    mMainView.addView(parentId, new RemoteViews(packageName, R.layout.separator));*/
            }

            // this is fairly redundant, as we'll call it again in CreateWeek() very soon
            SetClickIntent(context, 0);
        }

        public void CreateWeek(Context context, AppWidgetManager appWidgetManager, int id)
        {
            FLogger.Log(TAG, "CreateWeek");
            if (mBusy)
            {
                // if we call CreateWeek() while another is in flight,
                // Process() will double fire
                // i can't see a problem with that currently, but it is weird
                FLogger.Log(TAG, "Abort: busy"); // however, during normal flow: if we break once, i suspect we break forever
                return;
            }
            mBusy = true;

            mAppWidgetManager = appWidgetManager;
            mAppWidgetId = id;

            List<String> disabledCalendars = CalendarPreferences.GetDisabledCalendars(context);
            new Week(context, mLogContext, Week.GetTodayStart(), Week.DefaultNumDays, disabledCalendars, this);

            // update the click intent from the current time
            SetClickIntent(context, PendingIntent.FLAG_UPDATE_CURRENT);
        }

        // Week.Handler callback
        public void Process(Day[] days, boolean valid)
        {
            FLogger.Log(TAG, "Process");

            boolean applyData = valid;
            if (valid)
            {
                // first time we get valid data, set flag
                mHasValidData = true;
            }
            else
            {
                // if we've never had valid data
                if (!mHasValidData)
                {
                    // show the invalid data (the error text)
                    applyData = true;
                }
                // otherwise, just keep the previous data, it's better than nothing
            }

            if (applyData)
            {
                for(int dayIndex = 0; dayIndex < 7; ++dayIndex)
                {
                    WidgetDay widgetDay = mDayViews[dayIndex];
                    Day day = days[dayIndex];

                    widgetDay.Set(mContext, day);
                }
            }

            // Instruct the widget manager to update the widget
            FLogger.Log(TAG, "Calling updateAppWidget");
            mAppWidgetManager.updateAppWidget(mAppWidgetId, mMainView);

            mBusy = false;
        }

        void SetClickIntent(Context context, int flags)
        {
            int action = CalendarPreferences.GetWidgetClickAction(context);
            switch(CalendarPreferences.WidgetClickAction.values()[action])
            {
                case ApplicationWeekView:
                case ApplicationMonthView:
                {
                    Intent intent = new Intent(context, CalendarActivity.class);
                    PendingIntent pendingIntent = PendingIntent.getActivity(context, 1, intent, flags | PendingIntent.FLAG_IMMUTABLE);
                    mMainView.setOnClickPendingIntent(R.id.widget_layout, pendingIntent);
                }
                break;

                case GoogleCalendar:
                {
                    // possibly we could change it so if we don't have calendar permissions
                    // this triggers configure behaviour
                    Uri.Builder builder = CalendarContract.CONTENT_URI.buildUpon();
                    builder.appendPath("time");
                    ContentUris.appendId(builder, Calendar.getInstance().getTimeInMillis());

                    Intent intent = new Intent(Intent.ACTION_VIEW)
                            .setData(builder.build());
                    PendingIntent pendingIntent = PendingIntent.getActivity(context, 1, intent, flags | PendingIntent.FLAG_IMMUTABLE);
                    mMainView.setOnClickPendingIntent(R.id.widget_layout, pendingIntent);
                }
                break;
            }
        }
    }

    // lookup map
    static final boolean UseCache = false; // #BITMAP_TODO disabling cache, may remove: afaics with this enabled, profiler is showing bitmaps are never deallocated when we refresh the widget (by dragging to 'config')
    static HashMap<Integer, WidgetData> mWidgetData = new HashMap<>();

    @SuppressLint("DefaultLocale")
    private static String MakeWidgetTag(int appWidgetId){
        return "W" + String.format("%02d", appWidgetId);
    }

    // updater
    public static void updateAppWidget(
            Context context,
            AppWidgetManager appWidgetManager,
            int appWidgetId)
    {
        String WIDGET_TAG = MakeWidgetTag(appWidgetId);

        FLogger.Init(context); // TODO: move me to some common activity
        FLogger.Log(WIDGET_TAG, "main updateAppWidget");

        if (DebugClose)
        {
            StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder()
                    .detectLeakedClosableObjects()
                    .penaltyLog()
                    .build());
        }

        // setup data, if it's not done already
        WidgetData data = mWidgetData.get(appWidgetId);
        if (data == null)
        {
            FLogger.Log(WIDGET_TAG, "no cached data for " + appWidgetId + ": creating");

            data = new WidgetData(context, WIDGET_TAG);
            if (UseCache)
                mWidgetData.put(appWidgetId, data);
        }
        else
        {
            FLogger.Log(WIDGET_TAG, "found cached data for " + appWidgetId);
        }

        // run create week, this will do some work and ultimately
        // call appWidgetManager.updateAppWidget
        data.CreateWeek(context, appWidgetManager, appWidgetId);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds)
    {
        // There may be multiple widgets active, so update all of them
        for (int appWidgetId : appWidgetIds)
        {
            String WIDGET_TAG = MakeWidgetTag(appWidgetId);
            AppWidgetProviderInfo info = appWidgetManager.getAppWidgetInfo(appWidgetId);
            if (info == null)
                FLogger.Log(WIDGET_TAG, "MainWidget.onUpdate " + Integer.toString(appWidgetId) + " NULL");
            else if (info.initialLayout == Layout)
            {
                FLogger.Log(WIDGET_TAG, "MainWidget.onUpdate " + Integer.toString(appWidgetId) + " ok");
                updateAppWidget(context, appWidgetManager, appWidgetId);
            }
        }
    }

    @Override
    public void onEnabled(Context context)
    {
        // Enter relevant functionality for when the first widget is created
        FLogger.Log(TAG, "onEnabled");
    }

    @Override
    public void onDisabled(Context context)
    {
        // Enter relevant functionality for when the last widget is disabled
        FLogger.Log(TAG, "onDisabled");
    }

    @Override
    public void onReceive(Context context, Intent intent)
    {
        FLogger.Init(context); // TODO: move me to some common activity

        super.onReceive(context, intent);

        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
        int[] widgetIds = appWidgetManager.getAppWidgetIds(new ComponentName(context, CalendarWidget.class));
        String action = intent.getAction();
        boolean update = false;

        switch(action)
        {
            case Intent.ACTION_DATE_CHANGED:
            case Intent.ACTION_TIME_CHANGED:
            case Intent.ACTION_TIMEZONE_CHANGED:
            case Intent.ACTION_BOOT_COMPLETED: // Alarm.set() call is in widget update
            case Intent.ACTION_PROVIDER_CHANGED: // calendar changed event
                update = true;
                break;
        }

        if (update)
        {
            for(int widgetId : widgetIds)
            {
                String WIDGET_TAG = MakeWidgetTag(widgetId);
                FLogger.Log(WIDGET_TAG, "onReceive " + action + " for id " + widgetId);
                updateAppWidget(context, appWidgetManager, widgetId);
            }
        }

        boolean debug = false;
        if (debug)
        {
            for (int id : widgetIds)
            {
                FLogger.Log(TAG, "onReceive " + id);
                WidgetData data = mWidgetData.get(id);
                boolean ok = (data != null);
                FLogger.Log(TAG, "- " + id + " " + (ok ? "valid" : "null"));
            }
        }
    }

    /*
    // debug to force update when you resize - currently only possibly on my tablet
    public void onAppWidgetOptionsChanged(
        Context context, AppWidgetManager appWidgetManager,
        int appWidgetId, Bundle newOptions)
    {
        FLogger.Log(TAG, "onAppWidgetOptionsChanged " + appWidgetId);
        updateAppWidget(context, appWidgetManager, appWidgetId);
    } */
}
