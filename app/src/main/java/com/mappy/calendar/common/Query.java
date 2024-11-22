package com.mappy.calendar.common;

import android.content.Context;

import androidx.core.content.ContextCompat;
import androidx.loader.content.CursorLoader;
import androidx.loader.content.Loader;

import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.CalendarContract;
import android.util.Log;

import com.mappy.calendar.application.R;

/**
 * Created by mappy on 08/12/2016.
 *
 * This issues a query given the given parameters
 * and calls back your supplied ResultsHandler with the results
 */

class Query
    implements Loader.OnLoadCompleteListener<Cursor>
{
    //
    // public interface
    //

    public interface ResultsHandler
    {
        public void ProcessResults(Results results);
    }

    public Query(Context context, long start, long end, ResultsHandler resultsHandler)
    {
        mContext = context;
        mStart = start;
        mEnd = end;
        mResultsHandler = resultsHandler;

        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED)
        {
            // if we've got here, likely we're a widget and the permissions haven't
            // been accepted through the main app (where it's much simpler to do so,
            // because it has an activity)
            // create a garbage event so we have something to show
            String texts[] =
            {
                "no", "perms", "launch", "main", "app", "to", "fix"
            };

            Results results = new Results();
            long dayLength = 24 * 60 * 60 * 1000;
            for(String text : texts)
            {
                Results.Event event = new Results.Event();
                event.start = start;
                event.end = start + dayLength - 2; // -2 is sus
                event.title = text;
                results.events.add(event);
                start += dayLength;
            }

            mResultsHandler.ProcessResults(results);
        }
        else
        {
            LoadEvents();
        }
    }

    //
    // private interface
    //

    private static final String TAG = Query.class.getName();

    private static final int MY_LOADER_ID = 0;

    // private data
    private long mStart;
    private long mEnd;
    private Context mContext;
    private ResultsHandler mResultsHandler;
    CursorLoader mCursorLoader;

    private void LoadEvents()
    {
        Log.d(TAG, "Querying calendar events from " + mStart + " to " + mEnd);

        // TODO: move this our and make ids for the returns rather than fetching by int index
        String[] EVENT_PROJECTION = new String[]{
                //CalendarContract.Events.CALENDAR_ID,
                CalendarContract.Events._ID,
                CalendarContract.Events.TITLE,
                // DEBUG
                CalendarContract.Events.DTSTART,
                CalendarContract.Events.DTEND,
        };

        // or, CONTENT_BY_DAY_URI example here https://github.com/CyanogenMod/android_packages_apps_Calendar/blob/cm-12.0/src/com/android/calendar/Event.java#L307
        // find events which start before the end of today (ie. discard events which start after today)
        // and those which end before the start of today (ie. discard events which end before today)
        String selection = "(" +
                "(" + CalendarContract.Events.DTSTART + " <= " + mEnd + ") AND " +
                "(" + CalendarContract.Events.DTEND + " > " + mStart + ") AND " +
                "(" + CalendarContract.Events.VISIBLE + " == " + "1))";

        mCursorLoader = new CursorLoader(
                mContext,
                CalendarContract.Events.CONTENT_URI,
                EVENT_PROJECTION,
                selection,
                null,
                CalendarContract.Events.DTSTART + " ASC");
        mCursorLoader.registerListener(MY_LOADER_ID, this);
        // also registerOnLoadCanceledListener?
        mCursorLoader.startLoading();
    }

    public void onLoadComplete(Loader<Cursor> loader, Cursor data)
    {
        Log.d(TAG, "Query completed, processing Events");

        Results results = new Results();

        while (data.moveToNext())
        {
            // Get the field values
            long calID = data.getLong(0);
            String title = data.getString(1);
            String startString = data.getString(2);
            String endString = data.getString(3); // beware 'inclusive' end dates

            // Do something with the values...
            Log.d(TAG, "- " + title + " " + startString + ".." + endString);

            Results.Event event = new Results.Event();
            event.start = Long.parseLong(startString);
            event.end = Long.parseLong(endString);
            event.title = title;

            results.events.add(event);
        }

        Log.d(TAG, "Done");

        mResultsHandler.ProcessResults(results);
    }
}
