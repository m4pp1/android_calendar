package com.example.mappy.myfirstapp;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Intent;
import android.net.Uri;
import android.provider.CalendarContract;
import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.support.v4.app.FragmentActivity;
import android.view.View;
import android.widget.LinearLayout;

import java.util.Calendar;
import java.util.Date;

public class MainActivity extends FragmentActivity
{
    private static final String TAG = MainActivity.class.getName();

    int fragmentIds[] =
    {
        R.id.dow1,
        R.id.dow2,
        R.id.dow3,
        R.id.dow4,
        R.id.dow5,
        R.id.dow6,
        R.id.dow7,
    };

    DayFragment dayFragments[];

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        int numDays = fragmentIds.length;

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

        // populate events for each day
        ContentResolver cr = getContentResolver();
        Calendar dayStart = GetTodayStart();
        Calendar dayEnd = GetTodayEnd();

        // temp hack
        /*dayStart = AdvanceOneDay(dayStart);
        dayEnd = AdvanceOneDay(dayEnd);*/
        /*dayStart.roll(Calendar.DATE, -1);
        dayEnd.roll(Calendar.DATE, -1);*/

        for(int i = 0; i < numDays; ++i)
        {
            DayFragment day = dayFragments[i];

            // set it's data
            day.Setup(i, cr, dayStart, dayEnd);

            // advance to next day
            dayStart = AdvanceOneDay(dayStart);
            dayEnd = AdvanceOneDay(dayEnd);
        }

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

    public void OnWindowClick()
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
