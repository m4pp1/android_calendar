package com.example.mappy.common;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.support.annotation.NonNull;
import android.support.v4.app.ActivityCompat;
import android.support.v4.app.LoaderManager;
import android.support.v4.content.ContextCompat;
import android.support.v4.content.CursorLoader;
import android.support.v4.content.Loader;
import android.support.v4.widget.SimpleCursorAdapter;
import android.support.v7.app.AppCompatActivity;
import android.util.Log;
import android.support.v4.app.FragmentActivity;

import com.example.mappy.myfirstapp.R;

import static junit.framework.Assert.fail;

/**
 * Created by mappy on 08/12/2016.
 *
 * This issues a query given the given parameters
 * and calls back your supplied ResultsHandler with the results
 */

class Query
    //extends FragmentActivity // needed to catch onRequestPermissionsResult
    //extends AppCompatActivity
    //implements LoaderManager.LoaderCallbacks<Cursor>
    implements CursorLoader.OnLoadCompleteListener<Cursor>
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

        // TODO: we've lost all the permission stuff, as i couldn't figure out how to do it without an Activity
        // http://stackoverflow.com/questions/32292675/how-to-request-permissions-from-a-service-in-android-marshmallow
        // has a couple of good ideas
        LoadEvents();
    }

    //
    // private interface
    //

    private static final String TAG = Query.class.getName();

    // permissions
    private static final int MY_PERMISSIONS_REQUEST_READ_CONTACTS = 0;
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
            String endString = data.getString(3);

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
