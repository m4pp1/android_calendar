package com.mappy.widgets.calendar.application;

import android.Manifest;
import android.content.ContentUris;
import android.content.Intent;
import android.net.Uri;
import android.provider.CalendarContract;
import android.os.Bundle;

import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;

import com.mappy.widgets.R;
import com.mappy.widgets.common.PermissionsRequiringActivity;
import com.mappy.widgets.calendar.util.Day;
import com.mappy.widgets.calendar.util.Week;
import com.mappy.widgets.common.Resurrector;

public class CalendarActivity
    extends PermissionsRequiringActivity
    implements PermissionsRequiringActivity.Callback, Week.Handler
{
    private static final String TAG = "Calendar.Activity";

    private final int mDayViewIds[] =
    {
        R.id.day1,
        R.id.day2,
        R.id.day3,
        R.id.day4,
        R.id.day5,
        R.id.day6,
        R.id.day7,
    };

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.calendar_activity_main);

        String[] calendarPermissions = { Manifest.permission.READ_CALENDAR };
        StartRequestingPermissions(calendarPermissions, this);

        // since this is the launch activity, we can resurrect our widgets here too
        // as they get stomped each time we run the debugger
        Resurrector.ResurrectWidgets(this);
    }

    // PermissionsRequiringActivity.Callback
    public void OnResult(boolean success)
    {
        // note: ignore 'success' and just run anyway
        LetsGo();
    }

    private void LetsGo()
    {
        // create week (and start its query)
        Week week = new Week(getApplicationContext(), Week.GetTodayStart(), this);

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

    // Week.Handler
    public void Process(Day[] days)
    {
        for(int dayIndex = 0; dayIndex < 7; ++dayIndex)
        {
            View dayView = findViewById(mDayViewIds[dayIndex]);
            Day day = days[dayIndex];

            TextView dowText = (TextView) dayView.findViewById(R.id.dow);
            dowText.setText(day.mDOWString);

            TextView domText = (TextView) dayView.findViewById(R.id.dom);
            domText.setText(Integer.toString(day.mDOM));

            int rowIDs[] =
            {
                R.id.event1,
                R.id.event2,
                R.id.event3,
                R.id.event4,
            };

            for(int rowIndex = 0; rowIndex < Day.NumRows; ++rowIndex)
            {
                int rowID = rowIDs[rowIndex];
                TextView rowText = (TextView) dayView.findViewById(rowID);

                rowText.setHint("");
                rowText.setText(day.mRows[rowIndex]);
            }
        }
    }

    private void OnWindowClick()
    {
        Log.d(TAG, "OnWindowClick");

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
}
