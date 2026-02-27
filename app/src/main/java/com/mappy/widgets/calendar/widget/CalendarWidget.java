package com.mappy.widgets.calendar.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.CalendarContract;
import android.view.View;
import android.widget.RemoteViews;

import com.mappy.widgets.calendar.application.CalendarActivity;
import com.mappy.widgets.calendar.util.Day;
import com.mappy.widgets.calendar.util.DayEvent;
import com.mappy.widgets.calendar.util.Week;
import com.mappy.widgets.R;
//import com.mappy.widgets.common.Alarm; // TODO: remove all this once we're happy it's still working
import com.mappy.loglib.FLogger;
import com.mappy.widgets.common.Preferences;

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
    //private static Alarm.Config AlarmConfig = new Alarm.Config(CalendarWidget.class, "REFRESH_WIDGET", 60);
    public static int Layout = R.layout.widget_week;

    // data to keep per id
    private static class WidgetData
        implements Week.Handler
    {
        private String _TAG = "Cal.Widget";
        private String mLogContext;
        private String TAG;
        private void SetTag(String logContext) { mLogContext = logContext; TAG = logContext + " " + _TAG; };

        Context mContext;
        RemoteViews mMainView;
        RemoteViews mDayViews[] = new RemoteViews[Week.NumDays];
        AppWidgetManager mAppWidgetManager;
        int mAppWidgetId;
        boolean mBusy;
        boolean mHasValidData = false;

        // hack: we seem to need this first time,
        // but multiple calls cause the ui to get re-added (seemingly without a ctor call)
        boolean mFirstUpdate = true;

        WidgetData(Context context, String logContext)
        {
            SetTag(logContext);

            FLogger.Log(TAG, "ctor");
            mContext = context;

            String packageName = context.getPackageName();
            mMainView = new RemoteViews(packageName, R.layout.widget);

            mMainView.removeAllViews(R.id.widget_layout); // afaics this prevents duplicate adds

            int parentId = R.id.widget_layout;

            for(int i = 0; i < Week.NumDays; i++)
            {
                RemoteViews dayView = new RemoteViews(packageName, R.layout.widget_week_day);
                dayView.setTextViewText(R.id.dow, "Loading");
                dayView.setTextViewText(R.id.dom, "?");
                dayView.setTextViewText(R.id.event1, "Please");
                dayView.setTextViewText(R.id.event2, "Wait");
                dayView.setTextViewText(R.id.event3, "");
                dayView.setTextViewText(R.id.event4, "");

                mMainView.addView(parentId, dayView);
                mDayViews[i] = dayView;

                /*if (i != Week.NumDays - 1)
                    mMainView.addView(parentId, new RemoteViews(packageName, R.layout.separator));*/
            }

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
                return;
            }
            mBusy = true;

            mAppWidgetManager = appWidgetManager;
            mAppWidgetId = id;

            List<String> disabledCalendars = Preferences.GetDisabledCalendars(context);
            new Week(context, mLogContext, Week.GetTodayStart(), disabledCalendars, this);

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
                    RemoteViews dayView = mDayViews[dayIndex];
                    Day day = days[dayIndex];

                    // only android 12 actually does the masking
                    //if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S)
                    {
                        int dowIDs[] =
                        {
                            R.drawable.day_border_top_dow0,
                            R.drawable.day_border_top_dow1,
                            R.drawable.day_border_top_dow2,
                            R.drawable.day_border_top_dow3,
                            R.drawable.day_border_top_dow4,
                            R.drawable.day_border_top_dow5,
                            R.drawable.day_border_top_dow6,
                        };

                        dayView.setInt(R.id.header, "setBackgroundResource", dowIDs[day.mDOW]);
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
                        DayEvent event =  day.mRows[rowIndex];
                        String text = (event != null) ? event.mTitle : "";
                        int visiblity = (event != null) ? View.VISIBLE : View.INVISIBLE;

                        dayView.setTextViewText(eventIDs[rowIndex], text);
                        dayView.setViewVisibility(eventIDs[rowIndex], visiblity);
                    }
                }
            }

            // Instruct the widget manager to update the widget
            //if (mFirstUpdate) << this initially appeared to avoid duplicate adds
            {
                FLogger.Log(TAG, "Calling updateAppWidget (mFirstUpdate=" + mFirstUpdate + ")");
                mAppWidgetManager.updateAppWidget(mAppWidgetId, mMainView);
                mFirstUpdate = false;
            }

            // Primarily for debugging: ensure timer is set up
            // (ideally we'd have done this on reconfigure, but we'd need to queue until after update)
            //Alarm.set(mContext, AlarmConfig, null, true);

            mBusy = false;
        }

        void SetClickIntent(Context context, int flags)
        {
            int action = Preferences.GetInt(context, Preferences.KEY_WIDGET_CLICK_ACTION, 0);
            switch(Preferences.WidgetClickAction.values()[action])
            {
                case ApplicationWeekView:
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
    static HashMap<Integer, WidgetData> mWidgetData = new HashMap<Integer, WidgetData>();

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

        /* see Week.onLoadComplete()
        StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .penaltyLog()
                .build());
        */

        // setup data, if it's not done already
        WidgetData data = mWidgetData.get(Integer.valueOf(appWidgetId));
        if (data == null)
        {
            FLogger.Log(WIDGET_TAG, "no cached data for " + appWidgetId + ": creating");


            data = new WidgetData(context, WIDGET_TAG);
            mWidgetData.put(Integer.valueOf(appWidgetId), data);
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
        //Alarm.set(context, AlarmConfig, null, false);
    }

    @Override
    public void onDisabled(Context context)
    {
        // Enter relevant functionality for when the last widget is disabled
        FLogger.Log(TAG, "onDisabled");
        //Alarm.cancel(context, AlarmConfig);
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

        //if (action.equals(AlarmConfig.mActionName))
        //    update = true;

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
