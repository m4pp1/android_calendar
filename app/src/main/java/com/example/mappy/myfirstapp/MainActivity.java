package com.example.mappy.myfirstapp;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.os.Bundle;
import android.support.annotation.NonNull;
import android.support.v4.app.ActivityCompat;
import android.support.v4.app.Fragment;
import android.support.v4.app.FragmentActivity;
import android.support.v4.app.LoaderManager;
import android.support.v4.content.ContextCompat;
import android.support.v4.content.CursorLoader;
import android.support.v4.content.Loader;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SimpleCursorAdapter;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;

import static junit.framework.Assert.assertTrue;
import static junit.framework.Assert.fail;

public class MainActivity extends FragmentActivity
        implements LoaderManager.LoaderCallbacks<Cursor>
{
    private static final String TAG = MainActivity.class.getName();

    // permissions
    private static final int MY_PERMISSIONS_REQUEST_READ_CONTACTS = 0;

    private final int fragmentIds[] =
    {
        R.id.dow1,
        R.id.dow2,
        R.id.dow3,
        R.id.dow4,
        R.id.dow5,
        R.id.dow6,
        R.id.dow7,
    };
    private final int numDays = fragmentIds.length;

    private DayFragment dayFragments[];

    private SimpleCursorAdapter mAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        //EnumerateCalendars();
        //EnumerateEvents();

        // populate dayFragments[]
        if (dayFragments == null)
        {
            dayFragments = new DayFragment[numDays];

            for(int i = 0; i < numDays; ++i)
            {
                dayFragments[i] = (DayFragment) getSupportFragmentManager().findFragmentById(fragmentIds[i]);
            }
        }

        SetupDayFragments();
        RequestPermissions();

        // install click handler
        LinearLayout root = (LinearLayout)findViewById(R.id.main_layout);
        root.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View view)
            {
                OnWindowClick();
            }
        });
    }

    private void SetupDayFragments()
    {
        // populate events for each day
        Calendar dayStart = GetTodayStart();
        Calendar dayEnd = GetTodayEnd();

        // temp hack
        /*dayStart.set(2016, 11, 27);
        dayEnd = (Calendar) dayStart.clone();
        dayEnd = AdvanceOneDay(dayStart);
        dayEnd.add(Calendar.MILLISECOND, -1); << doesn't work */
        /*for(int i = 0; i < 10; ++i) // 18 or 10
        {
            dayStart.add(Calendar.DATE, -1);
            dayEnd.add(Calendar.DATE, -1);
        }*/

        /*dayStart = AdvanceOneDay(dayStart);
        dayEnd = AdvanceOneDay(dayEnd);*/
        /*dayStart.roll(Calendar.DATE, -1);
        dayEnd.roll(Calendar.DATE, -1);*/

        for(int i = 0; i < numDays; ++i)
        {
            DayFragment day = dayFragments[i];

            // set it's data
            day.Setup(i, dayStart, dayEnd);

            // advance to next day
            dayStart = AdvanceOneDay(dayStart);
            dayEnd = AdvanceOneDay(dayEnd);
        }
    }

    private Calendar GetTodayStart()
    {
        Calendar startTime = Calendar.getInstance();
        startTime.setTime(new Date());
        startTime.set(Calendar.HOUR_OF_DAY, 0);
        startTime.set(Calendar.MINUTE, 0);
        startTime.set(Calendar.SECOND, 0);
        startTime.set(Calendar.MILLISECOND, 0);
        return startTime;
    }

    private Calendar GetTodayEnd()
    {
        Calendar endTime = Calendar.getInstance();
        endTime.setTime(new Date());
        endTime.set(Calendar.HOUR_OF_DAY, 23);
        endTime.set(Calendar.MINUTE, 59);
        endTime.set(Calendar.SECOND, 59);
        endTime.set(Calendar.MILLISECOND, 999);
        return endTime;
    }

    private Calendar AdvanceOneDay(Calendar calendar)
    {
        calendar.add(Calendar.DATE, 1);
        return calendar;
    }

    private void RequestPermissions()
    {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED)
        {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.READ_CALENDAR}, MY_PERMISSIONS_REQUEST_READ_CONTACTS);
            // continued in onRequestPermissionsResult()
        }
        else
        {
            // start right away
            LoadEvents();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String permissions[], @NonNull int[] grantResults)
    {
        switch (requestCode)
        {
            case MY_PERMISSIONS_REQUEST_READ_CONTACTS:
            {
                // If request is cancelled, the result arrays are empty.
                if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED)
                {
                    // permission was granted, yay! Do the
                    // contacts-related task you need to do.
                    LoadEvents();
                }
                else
                {

                    // permission denied, boo! Disable the
                    // functionality that depends on this permission.
                }
                return;
            }

            default:
                // other 'case' lines to check for other
                // permissions this app might request
                fail("unhandled permission callback");
                break;
        }
    }

    private void LoadEvents()
    {
        // Setup our adapter
        String[] fromColumns = {CalendarContract.Events.TITLE};
        int[] toViews = {R.id.event};

        mAdapter = new SimpleCursorAdapter(
                this,
                R.layout.day_fragment_event, // our custom row layout
                null, // null cursor
                fromColumns,
                toViews,
                0); // see FLAG_REGISTER_CONTENT_OBSERVER in https://developer.android.com/reference/android/widget/CursorAdapter.html
        getSupportLoaderManager().initLoader(0, null, this);
    }

    public Loader<Cursor> onCreateLoader(int id, Bundle args)
    {
        long startTime = dayFragments[0].mStartOfDay;
        long endTime = dayFragments[numDays - 1].mEndOfDay;

        Log.d(TAG, "Querying calendar events from " + startTime + " to " + endTime);

        // or, CONTENT_BY_DAY_URI example here https://github.com/CyanogenMod/android_packages_apps_Calendar/blob/cm-12.0/src/com/android/calendar/Event.java#L307
        // find events which start before the end of today (ie. discard events which start after today)
        // and those which end before the start of today (ie. discard events which end before today)
        String selection = "(" +
                "(" + CalendarContract.Events.DTSTART + " <= " + endTime + ") AND " +
                "(" + CalendarContract.Events.DTEND + " > " + startTime + ") AND " +
                "(" + CalendarContract.Events.VISIBLE + " == " + "1))";

        String[] EVENT_PROJECTION = new String[]{
                //CalendarContract.Events.CALENDAR_ID,
                CalendarContract.Events._ID,
                CalendarContract.Events.TITLE,
                // DEBUG
                CalendarContract.Events.DTSTART,
                CalendarContract.Events.DTEND,
        };

        return new CursorLoader(
                this,
                CalendarContract.Events.CONTENT_URI,
                EVENT_PROJECTION,
                selection,
                null,
                CalendarContract.Events.DTSTART + " ASC");
    }

    public void onLoadFinished(Loader<Cursor> loader, Cursor data)
    {
        mAdapter.swapCursor(data);

        Log.d(TAG, "Query completed, processing Events");

        for(int day = 0; day < numDays; ++day)
            dayFragments[day].ClearRows();

        while (data.moveToNext())
        {
            // Get the field values
            long calID = data.getLong(0);
            String title = data.getString(1);
            String startString = data.getString(2);
            String endString = data.getString(3);

            // Do something with the values...
            Log.d(TAG, "- " + title + " " + startString + ".." + endString);

            long startLong = Long.parseLong(startString);
            long endLong = Long.parseLong(endString);
            ProcessEvent(startLong, endLong, title);
        }

        Log.d(TAG, "Done");
    }

    public void onLoaderReset(Loader<Cursor> loader)
    {
        mAdapter.swapCursor(null);
    }

    private void ProcessEvent(long startLong, long endLong, String description)
    {
        int firstDay = GetFirstDayForEvent(startLong);
        int lastDay = GetLastDayForEvent(firstDay, endLong);

        int row = FindRowForEvent(firstDay, lastDay);
        if (row != -1)
        {
            SetRowData(firstDay, lastDay, row, description);
        }
    }

    private int GetFirstDayForEvent(long eventStart)
    {
        for(int day = 0; day < numDays; ++day)
        {
            if (eventStart <= dayFragments[day].mEndOfDay)
                return day;
        }

        fail("event couldn't be matched to a day");
        return -1;
    }

    private int GetLastDayForEvent(int startDay, long eventEnd)
    {
        for(int day = startDay; day < numDays; ++day)
        {
            if (eventEnd < dayFragments[day].mEndOfDay)
                return day;
        }

        return numDays - 1;
    }

    private int FindRowForEvent(int firstDay, int lastDay)
    {
        for(int row = 0; row < DayFragment.numRows; ++row)
        {
            Boolean ok = true;

            for(int day = firstDay; day <= lastDay; ++day)
            {
                if (dayFragments[day].IsRowInUse(row))
                    ok = false;
            }

            if (ok)
                return row;
        }

        return -1;
    }

    private void SetRowData(int firstDay, int lastDay, int row, String description)
    {
        for(int day = firstDay; day <= lastDay; ++day)
        {
            dayFragments[day].SetRowUsed(row, description);
        }
    }

    private void OnWindowClick()
    {
        Calendar currTime = Calendar.getInstance();
        long startMillis = currTime.getTimeInMillis();

        // https://developer.android.com/guide/topics/providers/calendar-provider.html#intent-view
        Uri.Builder builder = CalendarContract.CONTENT_URI.buildUpon();
        builder.appendPath("time");
        ContentUris.appendId(builder, startMillis);

        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setData(builder.build());
        startActivity(intent);
    }

    /*
    // ref: https://developer.android.com/guide/topics/providers/calendar-provider.html
    // and: https://developer.android.com/guide/topics/providers/content-provider-basics.html
    private void EnumerateCalendars()
    {

        // Projection array. Creating indices for this array instead of doing
        // dynamic lookups improves performance.
        String[] EVENT_PROJECTION = new String[] {
                CalendarContract.Calendars._ID,                           // 0
                CalendarContract.Calendars.ACCOUNT_NAME,                  // 1
                CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,         // 2
                CalendarContract.Calendars.OWNER_ACCOUNT                  // 3
        };

        // The indices for the projection array above.
        final int PROJECTION_ID_INDEX = 0;
        final int PROJECTION_ACCOUNT_NAME_INDEX = 1;
        final int PROJECTION_DISPLAY_NAME_INDEX = 2;
        final int PROJECTION_OWNER_ACCOUNT_INDEX = 3;

        // Run query
        Cursor cur = null;
        ContentResolver cr = getContentResolver();

        // see here for permission warnings http://stackoverflow.com/questions/40236169/android-calendar-check-permission

        Uri uri = CalendarContract.Calendars.CONTENT_URI;
        // Submit the query and get a Cursor object back.
        //String[] selectionArgs = {""};
        cur = cr.query(uri, EVENT_PROJECTION, null, null, null);

        // Use the cursor to step through the returned records
        while (cur.moveToNext()) {
            long calID = 0;
            String displayName = null;
            String accountName = null;
            String ownerName = null;

            // Get the field values
            calID = cur.getLong(PROJECTION_ID_INDEX);
            displayName = cur.getString(PROJECTION_DISPLAY_NAME_INDEX);
            accountName = cur.getString(PROJECTION_ACCOUNT_NAME_INDEX);
            ownerName = cur.getString(PROJECTION_OWNER_ACCOUNT_INDEX);

            // Do something with the values...
            Log.d(TAG,
                    "displayName = " + displayName +
                    " accountName = " + accountName +
                    " ownerName = " + ownerName);
        }
    }*/

    /*
    private void EnumerateEvents()
    {
        Calendar startTime = GetTodayStart();
        Calendar endTime = GetTodayEnd();

        // or, CONTENT_BY_DAY_URI example here https://github.com/CyanogenMod/android_packages_apps_Calendar/blob/cm-12.0/src/com/android/calendar/Event.java#L307
        String selection = "(" +
                "(" + CalendarContract.Events.DTSTART + " >= " + startTime.getTimeInMillis() + ") AND " +
                "(" + CalendarContract.Events.DTSTART + " <= " + endTime.getTimeInMillis() + ") AND " +
                "(" + CalendarContract.Events.VISIBLE + " == " + "1))";

        // Projection array. Creating indices for this array instead of doing
        // dynamic lookups improves performance.
        String[] EVENT_PROJECTION = new String[] {
                CalendarContract.Events.CALENDAR_ID,
                CalendarContract.Events.TITLE,
        };

        // The indices for the projection array above.
        final int PROJECTION_ID_INDEX = 0;
        final int PROJECTION_TITLE_INDEX = 1;

        // Run query
        Cursor cur = null;
        ContentResolver cr = getContentResolver();

        Uri uri = CalendarContract.Events.CONTENT_URI;
        // Submit the query and get a Cursor object back.
        //String[] selectionArgs = {""};
        cur = cr.query(uri, EVENT_PROJECTION, selection, null, null);

        // Use the cursor to step through the returned records
        while (cur.moveToNext()) {
            long calID = 0;
            String title = null;

            // Get the field values
            calID = cur.getLong(PROJECTION_ID_INDEX);
            title = cur.getString(PROJECTION_TITLE_INDEX);

            // Do something with the values...
            Log.d(TAG, "title = " + title);
        }
    }
    */
}
