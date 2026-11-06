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

import com.mappy.calendar.data.Day;
import com.mappy.calendar.data.Event;
import com.mappy.calendar.data.Query;
import com.mappy.calendar.application.CalendarActivity;
import com.mappy.calendar.util.CalendarPreferences;
import com.mappy.calendar.util.Colors;
import com.mappy.calendar.R;
import com.mappy.loglib.FLogger;

import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

/**
 * Implementation of App Widget functionality.
 */
public class CalendarWidget
    extends AppWidgetProvider
{
    private static final String TAG = "Calendar.Widget";
    public static final int Layout = R.layout.widget_week;

    private static final boolean DebugClose = false; // see EventQuery.onLoadComplete()
    private static final boolean DebugRandomTimespanFills = false; // for testing bitmaps update
    private static final boolean DebugSleepBeforeShowingResults = false; // debug sleep, so we can confirm updateAppWidget() in WidgetData ctor works
    private static final boolean ProfileForceGC = true; // we don't need this, but it's useful for leak testing. note that RemoteViews .addView and .setImageViewBitmap allocate bitmaps
    private static final boolean UseBitmapCache = true; // true:alloc 84, false:alloc 112

    // data to keep per id
    private static class WidgetData
    {
        private String _TAG = "Cal.Widget";
        private String mLogContext;
        private String TAG;
        private void SetTag(String logContext) { mLogContext = logContext; TAG = logContext + " " + _TAG; };

        int mAppWidgetId;
        boolean mBusy;
        boolean mHasValidData = false;
        final WidgetDay[] mDayViews = new WidgetDay[Query.DefaultNumDays];

        static class WidgetDay
        {
            static final int[] EventIDs = { R.id.event1, R.id.event2, R.id.event3, R.id.event4 };
            static final String[] DefaultEventText = { "Please", "Wait", "", "" };
            static final int MaxWidth = 24 * 2; // half-hour resolution is sufficient

            final Bitmap[] mEventBitmaps = new Bitmap[EventIDs.length];

            WidgetDay(String packageName, RemoteViews parentView, int parentLayout, Context context)
            {
                if (UseBitmapCache)
                    for(int i = 0; i < EventIDs.length; ++i)
                        mEventBitmaps[i] = Bitmap.createBitmap(MaxWidth, 1, Bitmap.Config.ARGB_8888);

                Set(packageName, parentView, parentLayout, context, null);
            }

            public void Set(String packageName, RemoteViews parentView, int parentLayout, Context context, Day day)
            {
                RemoteViews dayView = new RemoteViews(packageName, R.layout.widget_week_day);
                if (day == null)
                {
                    dayView.setTextViewText(R.id.dow, "Loading");
                    dayView.setTextViewText(R.id.dom, "?");
                }
                else
                {
                    @DrawableRes int dowDrawable = Colors.GetDOWDrawable(context, day.mDOW);
                    dayView.setInt(R.id.header, "setBackgroundResource", dowDrawable);
                    dayView.setTextViewText(R.id.dow, day.mDOWString);
                    dayView.setTextViewText(R.id.dom, Integer.toString(day.mDOM));
                }

                Random random = new Random();
                Day.Fill dayFill = new Day.Fill();
                for(int rowIndex = 0; rowIndex < Day.NumRows; ++rowIndex)
                {
                    Event event =  (day != null) ? day.mRows[rowIndex] : null;

                    RemoteViews eventView = new RemoteViews(packageName, R.layout.widget_week_day_event);
                    if (day == null)
                    {
                        eventView.setTextViewText(R.id.event, DefaultEventText[rowIndex]);
                        eventView.setViewVisibility(R.id.event, View.VISIBLE);
                    }
                    else
                    {
                        String text = (event != null) ? event.mTitle : "";
                        int visibility = (event != null) ? View.VISIBLE : View.INVISIBLE;
                        eventView.setTextViewText(R.id.event, text);
                        eventView.setViewVisibility(R.id.event, visibility);
                    }

                    // #BITMAP_TODO: see elsewhere, i'm also questioning if it's worth storing these at all
                    // unless we re-create the bitmap here, the bitmap in the imageview doesn't get updated, ie.
                    // - if we don't call setImageViewBitmap() it doesn't notice anything has been changed
                    // - if we do call setImageViewBitmap(), it ignores it
                    // so instead the hope is this will mark it for recycling them immediately reuse it
                    /*if (mEventBitmaps[rowIndex] != null)
                        mEventBitmaps[rowIndex].recycle();
                    mEventBitmaps[rowIndex] = Bitmap.createBitmap(MaxWidth, 1, Bitmap.Config.ARGB_8888);*/

                    Bitmap bitmap;
                    if (UseBitmapCache)
                        bitmap = mEventBitmaps[rowIndex];
                    else
                        bitmap = Bitmap.createBitmap(MaxWidth, 1, Bitmap.Config.ARGB_8888);

                    bitmap.eraseColor(Color.TRANSPARENT);
                    if (event != null)
                    {
                        day.PopulateFill(event, dayFill);
                        FillBitmap(bitmap, dayFill, event.mColor, random);
                    }
                    eventView.setImageViewBitmap(R.id.imageView, null);
                    eventView.setImageViewBitmap(R.id.imageView, bitmap);

                    dayView.removeAllViews(EventIDs[rowIndex]);
                    dayView.addView(EventIDs[rowIndex], eventView);
                }

                parentView.addView(parentLayout, dayView);
            }

            void FillBitmap(Bitmap bitmap, Day.Fill fill, int color, Random random)
            {
                int l = (int) (fill.mStart * (float)MaxWidth);
                int r = (int) (fill.mEnd   * (float)MaxWidth);

                if (DebugRandomTimespanFills)
                {
                    l = random.nextInt(MaxWidth);
                    r = random.nextInt(MaxWidth);
                    if (r < l)
                    {
                        int temp = l;
                        l = r;
                        r = temp;
                    }
                }

                int colorR = color & 0xff;
                int colorG = (color >> 8) & 0xff;
                int colorB = (color >> 16) & 0xff;
                int colorA = (int)(Day.FillOpacity * (float)0xff);
                color = colorR | (colorG << 8) | (colorB << 16) | (colorA << 24);

                for(int x = l; x < r; ++x)
                    bitmap.setPixel(x, 0, color);
            }
        };

        WidgetData(Context context, AppWidgetManager appWidgetManager, int id, String logContext)
        {
            SetTag(logContext);

            FLogger.Log(TAG, "ctor");
            mAppWidgetId = id;

            String packageName = context.getPackageName();
            RemoteViews mainView = new RemoteViews(packageName, R.layout.widget);
            mainView.removeAllViews(R.id.widget_layout); // afaics this prevents duplicate adds

            int parentId = R.id.widget_layout;

            for(int i = 0; i < Query.DefaultNumDays; i++)
            {
                mDayViews[i] = new WidgetDay(packageName, mainView, parentId, context);

                /*if (i != Week.NumDays - 1)
                    mMainView.addView(parentId, new RemoteViews(packageName, R.layout.separator));*/
            }

            // this is fairly redundant, as we'll call it again in CreateWeek() very soon
            SetClickIntent(context, 0, mainView);

            // we didn't use to need this line, because Process() would have done it,
            // but because we don't store mainView any more, we can't.
            // this will likely introduce flicker
            appWidgetManager.updateAppWidget(mAppWidgetId, mainView);
        }

        public void CreateWeek(Context context, AppWidgetManager appWidgetManager)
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

            List<String> disabledCalendars = CalendarPreferences.GetDisabledCalendars(context);
            new Query(context, mLogContext, Query.GetTodayStart(), Query.DefaultNumDays, disabledCalendars, new Query.Handler()
            {
                @Override
                public void Process(Query query, Day[] days, boolean valid)
                {
                    ProcessResults(context, appWidgetManager, days, valid);
                }
            });

            // update the click intent from the current time
            //SetClickIntent(context, PendingIntent.FLAG_UPDATE_CURRENT, mainView); << removing, see new call in ctor
        }

        // Week.Handler callback
        public void ProcessResults(Context context, AppWidgetManager appWidgetManager, Day[] days, boolean valid)
        {
            FLogger.Log(TAG, "Process");

            if (DebugSleepBeforeShowingResults)
            {
                try
                {
                    Thread.sleep(4000);
                }
                catch (Exception e)
                {
                    FLogger.Log(TAG, "Sleep failed " + e.toString());
                }
            }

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
                String packageName = context.getPackageName();
                RemoteViews mainView = new RemoteViews(packageName, R.layout.widget);
                mainView.removeAllViews(R.id.widget_layout); // afaics this prevents duplicate adds
                int parentId = R.id.widget_layout;

                for(int dayIndex = 0; dayIndex < 7; ++dayIndex)
                {
                    WidgetDay widgetDay = mDayViews[dayIndex];
                    Day day = days[dayIndex];

                    widgetDay.Set(packageName, mainView, parentId, context, day);
                }

                // set intent before updateAppWidget()
                SetClickIntent(context, PendingIntent.FLAG_UPDATE_CURRENT, mainView);

                // Instruct the widget manager to update the widget
                FLogger.Log(TAG, "Calling updateAppWidget");
                appWidgetManager.updateAppWidget(mAppWidgetId, mainView);

                if (ProfileForceGC)
                    Runtime.getRuntime().gc();
            }

            mBusy = false;
        }

        void SetClickIntent(Context context, int flags, RemoteViews mainView)
        {
            int action = CalendarPreferences.GetWidgetClickAction(context);
            switch(CalendarPreferences.WidgetClickAction.values()[action])
            {
                case ApplicationWeekView:
                case ApplicationMonthView:
                {
                    Intent intent = new Intent(context, CalendarActivity.class);
                    PendingIntent pendingIntent = PendingIntent.getActivity(context, 1, intent, flags | PendingIntent.FLAG_IMMUTABLE);
                    mainView.setOnClickPendingIntent(R.id.widget_layout, pendingIntent);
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
                    mainView.setOnClickPendingIntent(R.id.widget_layout, pendingIntent);
                }
                break;
            }
        }
    }

    // lookup map
    static final boolean UseCache = true; // disable only really for debugs now
    static HashMap<Integer, WidgetData> mWidgetData = new HashMap<>();

    @SuppressLint("DefaultLocale")
    private static String MakeWidgetTag(int appWidgetId){
        return "W" + String.format("%02d", appWidgetId);
    }

    // updater
    public static void updateAppWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId)
    {
        String WIDGET_TAG = MakeWidgetTag(appWidgetId);

        FLogger.Init(context); // TODO: move me to some common activity
        FLogger.Log(WIDGET_TAG, "main updateAppWidget");

        if (DebugClose)
        {
            // - note: you can click on the source it links to and set breakpoints there
            // - beware: https://stackoverflow.com/questions/67444092/how-to-debug-leak-caused-by-unixdirectorystream-in-android-app
            //   which seems to be the cause of "A resource failed to call close"
            StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder()
                    .detectAll()
                    .detectLeakedClosableObjects()
                    .penaltyLog()
                    //.penaltyDeath()
                    .build());
        }

        // setup data, if it's not done already
        WidgetData data = mWidgetData.get(appWidgetId);
        if (data == null)
        {
            FLogger.Log(WIDGET_TAG, "no cached data for " + appWidgetId + ": creating");

            data = new WidgetData(context, appWidgetManager, appWidgetId, WIDGET_TAG);
            if (UseCache)
                mWidgetData.put(appWidgetId, data);
        }
        else
        {
            FLogger.Log(WIDGET_TAG, "found cached data for " + appWidgetId);
        }

        // run create week, this will do some work and ultimately
        // call appWidgetManager.updateAppWidget
        data.CreateWeek(context, appWidgetManager);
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
