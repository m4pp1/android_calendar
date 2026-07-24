package com.mappy.calendar.util;

import android.content.ContentUris;
import android.content.Context;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.loader.content.CursorLoader;
import androidx.loader.content.Loader;

import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.text.format.Time;
import android.util.Log;

import com.mappy.loglib.FLogger;

import java.security.InvalidParameterException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

/**
 * Created by mappy on 08/12/2016.
 *
 * This issues a query given the given parameters
 * and calls back your supplied ResultsHandler with the results
 */

class EventQuery
    implements Loader.OnLoadCompleteListener<Cursor>
{
    private String _TAG = "Cal.Query";
    private String mLogPrefix;
    private String TAG;
    private void SetTag(String logPrefix) { mLogPrefix = logPrefix; TAG = logPrefix + " " + _TAG; }

    //
    // public interface
    //

    public static final boolean QueryDebug = false;
    public static boolean VerboseQuery = false;

    public static class Results
    {
        public long mStart, mEnd;
        public ArrayList<Event> mEvents = new ArrayList<>();
    }

    public interface ResultsHandler
    {
        void ProcessResults(Results results, int param, boolean valid);
    }

    public EventQuery(Context context, String logContext, Calendar start, Calendar end, List<String> disabledCalendars, ResultsHandler resultsHandler, int resultsParam)
    {
        SetTag(logContext);

        mContext = context;
        mRefCalendar = (Calendar)start.clone();
        mDisabledCalendars = disabledCalendars;
        mResultsHandler = resultsHandler;
        mResultsParam = resultsParam;

        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED)
        {
            // this should have been caught in caller (Week)
            throw new InvalidParameterException();
        }
        else
        {
            LoadEvents(start, end);
        }
    }

    //
    // private interface
    //

    private static final int MY_LOADER_ID = 0;

    // private data
    private long mStart;
    private long mEnd;
    private final Context mContext;
    private final Calendar mRefCalendar;
    private final List<String> mDisabledCalendars;
    private final ResultsHandler mResultsHandler;
    private final int mResultsParam;

    private static int GetOffsetMS(Calendar calendar)
    {
        return
            calendar.get(Calendar.DST_OFFSET) +
            calendar.get(Calendar.ZONE_OFFSET);
    }

    private void LoadEvents(Calendar start, Calendar end)
    {
        // TODO: move this our and make ids for the returns rather than fetching by int index
        String[] EVENT_PROJECTION = new String[]{
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.EVENT_COLOR,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.EVENT_TIMEZONE,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.START_DAY,
                CalendarContract.Instances.END_DAY,
                CalendarContract.Events.CALENDAR_ID,
        };

        long rawStartMS = start.getTimeInMillis();
        long rawEndMS = end.getTimeInMillis();

        int startOffsetMS = GetOffsetMS(start);
        int endOffsetMS = GetOffsetMS(end);

        mStart = rawStartMS + startOffsetMS;
        mEnd = rawEndMS + endOffsetMS;

        if (QueryDebug)
            Log.d(TAG, "Q " + dateify(mStart) + ".." + dateify(mEnd) + " day " + mResultsParam + " send");

        // or, CONTENT_BY_DAY_URI example here https://github.com/CyanogenMod/android_packages_apps_Calendar/blob/cm-12.0/src/com/android/calendar/Event.java#L307
        // find events which start before the end of today (ie. discard events which start after today)
        // and those which end before the start of today (ie. discard events which end before today)
        String selection = "(";

        selection += "(" + CalendarContract.Instances.VISIBLE + " == " + "1) ";

        for(String name : mDisabledCalendars)
            selection += " AND (" + CalendarContract.Instances.CALENDAR_DISPLAY_NAME + " != \"" + name + "\") ";

        // thanks
        // https://github.com/wmcmahan/react-native-calendar-events/issues/44 ->
        // https://github.com/wmcmahan/react-native-calendar-events/commit/b537bec3f132b2609f80f412cc9bf49723cbda32#diff-b395991ef749315b3a7c6c7d25f5933858480d4764cac0d9869fff3c75a4ba54R164
        Uri.Builder uriBuilder;
        boolean QueryByDay = true;
        //noinspection ConstantConditions
        if (QueryByDay)
        {
            // START_DAY/END_DAY need julian days (BEGIN/END use ms)
            // gripe: if we avoided deprecated api, we wouldn't get anything done in android :P
            int julianStart = Time.getJulianDay(rawStartMS, startOffsetMS / 1000);
            int julianEnd = Time.getJulianDay(rawEndMS - 1, endOffsetMS / 1000);

            uriBuilder = CalendarContract.Instances.CONTENT_BY_DAY_URI.buildUpon();
            ContentUris.appendId(uriBuilder, julianStart);
            ContentUris.appendId(uriBuilder, julianEnd);
        }
        else
        {
            uriBuilder= CalendarContract.Instances.CONTENT_URI.buildUpon();
            ContentUris.appendId(uriBuilder, mStart);
            ContentUris.appendId(uriBuilder, mEnd);

            selection +=
                "AND (" + CalendarContract.Instances.BEGIN + " < " + mEnd + ") " +
                "AND (" + CalendarContract.Instances.END + " > " + mStart + ") ";
        }

        selection += ")";

        /*
        Log.d(TAG, "DAY" + mResultsParam);
        Log.d(TAG, uriBuilder.toString());
        Log.d(TAG, selection);
        */

        Uri uri = uriBuilder.build();

        CursorLoader cursorLoader = new CursorLoader(
                mContext,
                uri,
                EVENT_PROJECTION,
                selection,
                null,
                /*CalendarContract.Instances.BEGIN + " ASC"*/null);
        cursorLoader.registerListener(MY_LOADER_ID, this);
        // also registerOnLoadCanceledListener?
        cursorLoader.startLoading();
    }

    public void onLoadComplete(@NonNull Loader<Cursor> loader, Cursor data)
    {
        if (VerboseQuery)
            FLogger.Log(TAG, "done. data " + ((data != null) ? "ok" : "null") + " @ " + mResultsParam);

        if (QueryDebug)
            Log.d(TAG, "Q " + dateify(mStart) + ".." + dateify(mEnd) + " day " + mResultsParam + " results");

        Results results = new Results();

        if (data == null)
        {
            // currently unclear why this happens, or what we should do in this case (eg. not trigger callback, retry)
            // but for now at least don't crash as afaics this prevents further updates
            //FLogger.Log(TAG, "Query.OnLoadComplete received null 'data' for day index " + mResultsParam);
        }
        else
        {
            results.mStart = mStart;
            results.mEnd = mEnd;

            while (data.moveToNext())
            {
                // Get the field values
                long eventId = data.getLong(0);
                String title = data.getString(1);
                int eventColor = data.getInt(2);
                String startString = data.getString(3);
                String endString = data.getString(4); // beware 'inclusive' end dates
                // #timezone: note google returns events in the current timezone,
                // this can be confirmed by looking at the 'timezone' member we get back.
                // the exception is all day events, details below:
                // - allDay is true for events which are explicitly marked all day in google calendar.
                // - note also that all day events are in UTC, everything else is local (here Europe/London),
                //   this can cause discrepancies when plotting their time range
                //   google notes "When formatting an all-day event, you must force TimeZone.getTimeZone("UTC") on your formatter
                //   to prevent the local device offset from shifting the date to the previous or next day."
                // - using the allDay field from the query: the 'tuesday' of a midday monday to midday wednesday event
                //   will not return 'all day', as the flag refers to the entire event.
                //   hence for this app, while we still query by day (and therefore create unique events per day)
                //   it's probably better to stick with my hacked calculation
                //   (though tbf it could easily be replicated in Day by doing a similar test with mOutStart/End as we do here)
                String timeZone = data.getString(5);
                boolean allDay = (data.getInt(6) != 0);

                int julianStartDay = data.getInt(7);
                int julianEndDay = data.getInt(8);
                int calendarID = data.getInt(9);

                // Do something with the values...
                Event event = new Event();
                event.mID = eventId;
                event.mStart = Long.parseLong(startString);
                event.mEnd = Long.parseLong(endString);
                event.mTitle = title;
                event.mColor = eventColor;
                //event.mAllDay = (event.mStart <= mStart && event.mEnd >= mEnd); // this is reliant on the query window only being a single day (as is the case at time of writing)
                event.mNumDays = (julianEndDay + 1) - julianStartDay;
                // see above for why this is commented out: event.mAllDay = allDay;
                event.mCalendarID = calendarID;

                if (allDay)
                {
                    // all day events will be in UTC, so need fixing
                    // - create a temp calendar from our reference (which had a timezone & dst)
                    // - adjust event start and end times for the offsets on those days
                    Calendar cal = (Calendar)mRefCalendar.clone();

                    cal.setTimeInMillis(event.mStart);
                    event.mStart -= cal.get(Calendar.ZONE_OFFSET);
                    event.mStart -= cal.get(Calendar.DST_OFFSET);

                    cal.setTimeInMillis(event.mEnd);
                    event.mEnd -= cal.get(Calendar.ZONE_OFFSET);
                    event.mEnd -= cal.get(Calendar.DST_OFFSET);
                }

                if (QueryDebug)
                    Log.d(TAG, "- " +
                        dateify(event.mStart) + ".." + dateify(event.mEnd) + " " +
                        event.mID +
                        " " + title +
                        " tz:" + timeZone +
                        " color:" + eventColor +
                        " allDay:" + allDay + "/" + allDay);

                results.mEvents.add(event);
            }
        }

        // Fix: A resource failed to call close
        // Identified the source with: https://stackoverflow.com/questions/56911580/w-system-a-resource-failed-to-call-release
        // Fixed with: https://stackoverflow.com/questions/8696146/can-you-use-a-loadermanager-from-a-service
        loader.unregisterListener(this);
        loader.cancelLoad();
        loader.stopLoading();
        loader.reset();

        if (QueryDebug)
            Log.d(TAG, "Q Done");

        mResultsHandler.ProcessResults(results, mResultsParam, true);
    }

    String dateify(long time)
    {
        // outputting a dumped utc time vs a properly formatted time have their merits
        // for now we'll output a pretty version
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(time)) + "." + (time % 1000);
    }
}
