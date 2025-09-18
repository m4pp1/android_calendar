package com.mappy.widgets.calendar.util;

import android.content.ContentUris;
import android.content.Context;

import androidx.core.content.ContextCompat;
import androidx.loader.content.CursorLoader;
import androidx.loader.content.Loader;

import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.util.Log;

import java.security.InvalidParameterException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/**
 * Created by mappy on 08/12/2016.
 *
 * This issues a query given the given parameters
 * and calls back your supplied ResultsHandler with the results
 */

class Query
    implements Loader.OnLoadCompleteListener<Cursor>
{
    private static final String TAG = "Calendar.Query";

    //
    // public interface
    //

    public static final boolean QueryDebug = false;

    public interface ResultsHandler
    {
        public void ProcessResults(Results results, int param);
    }

    public Query(Context context, long start, long end, List<String> disabledCalendars, ResultsHandler resultsHandler, int resultsParam)
    {
        mContext = context;
        mStart = start;
        mEnd = end;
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
            LoadEvents();
        }
    }

    //
    // private interface
    //

    private static final int MY_LOADER_ID = 0;

    // private data
    private long mStart;
    private long mEnd;
    private Context mContext;
    private List<String> mDisabledCalendars;
    private ResultsHandler mResultsHandler;
    private int mResultsParam;
    CursorLoader mCursorLoader;

    private void LoadEvents()
    {
        if (QueryDebug)
            Log.d(TAG, "Q " + dateify(mStart) + ".." + dateify(mEnd) + " day " + mResultsParam + " send");

        // TODO: move this our and make ids for the returns rather than fetching by int index
        String[] EVENT_PROJECTION = new String[]{
                //CalendarContract.Events.CALENDAR_ID,
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.EVENT_COLOR,
                // DEBUG
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
        };

        // or, CONTENT_BY_DAY_URI example here https://github.com/CyanogenMod/android_packages_apps_Calendar/blob/cm-12.0/src/com/android/calendar/Event.java#L307
        // find events which start before the end of today (ie. discard events which start after today)
        // and those which end before the start of today (ie. discard events which end before today)
        String selection = "(";

        selection +=
                "(" + CalendarContract.Instances.BEGIN + " < " + mEnd + ") AND " +
                "(" + CalendarContract.Instances.END + " > " + mStart + ") AND " +
                "(" + CalendarContract.Instances.VISIBLE + " == " + "1)";

        for(String name : mDisabledCalendars)
            selection += " AND (" + CalendarContract.Instances.CALENDAR_DISPLAY_NAME + " != \"" + name + "\")";

        selection += ")";

        // thanks
        // https://github.com/wmcmahan/react-native-calendar-events/issues/44 ->
        // https://github.com/wmcmahan/react-native-calendar-events/commit/b537bec3f132b2609f80f412cc9bf49723cbda32#diff-b395991ef749315b3a7c6c7d25f5933858480d4764cac0d9869fff3c75a4ba54R164
        Uri.Builder uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(uriBuilder, mStart);
        ContentUris.appendId(uriBuilder, mEnd);
        Uri uri = uriBuilder.build();

        mCursorLoader = new CursorLoader(
                mContext,
                uri,
                EVENT_PROJECTION,
                selection,
                null,
                /*CalendarContract.Instances.BEGIN + " ASC"*/null);
        mCursorLoader.registerListener(MY_LOADER_ID, this);
        // also registerOnLoadCanceledListener?
        mCursorLoader.startLoading();
    }

    public void onLoadComplete(Loader<Cursor> loader, Cursor data)
    {
        if (QueryDebug)
            Log.d(TAG, "Q " + dateify(mStart) + ".." + dateify(mEnd) + " day " + mResultsParam + " results");

        Results results = new Results();

        while (data.moveToNext())
        {
            // Get the field values
            long eventId = data.getLong(0);
            String title = data.getString(1);
            int eventColor = data.getInt(2);
            String startString = data.getString(3);
            String endString = data.getString(4); // beware 'inclusive' end dates

            // Do something with the values...
            DayEvent event = new DayEvent();
            event.id = eventId;
            event.start = Long.parseLong(startString);
            event.end = Long.parseLong(endString);
            event.title = title;
            event.color = eventColor;
            event.allDay = (event.start <= mStart && event.end >= mEnd); // this is reliant on the query window only being a single day (as is the case at time of writing)

            if (QueryDebug)
                Log.d(TAG, "- " + dateify(event.start) + ".." + dateify(event.end) + " " + title + " color:" + eventColor + " allDay:" + event.allDay);

            results.dayEvents.add(event);
        }

        // Fix: A resource failed to call close
        // Identified the source with: https://stackoverflow.com/questions/56911580/w-system-a-resource-failed-to-call-release
        // Fixed with: https://stackoverflow.com/questions/8696146/can-you-use-a-loadermanager-from-a-service
        mCursorLoader.unregisterListener(this);
        mCursorLoader.cancelLoad();
        mCursorLoader.stopLoading();
        mCursorLoader.reset();

        if (QueryDebug)
            Log.d(TAG, "Q Done");

        mResultsHandler.ProcessResults(results, mResultsParam);
    }

    private String dateify(long time)
    {
        // outputting a dumped utc time vs a properly formatted time have their merits
        // for now we'll output a pretty version
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(time)) + "." + (time % 1000);
    }
}
