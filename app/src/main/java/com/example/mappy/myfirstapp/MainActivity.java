package com.example.mappy.myfirstapp;

import android.content.ContentUris;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.os.Bundle;
import androidx.fragment.app.FragmentActivity;//import android.support.v4.app.FragmentActivity;
//import android.app.LoaderManager;//import android.support.v4.app.LoaderManager;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Date;

import com.example.mappy.common.Day;
import com.example.mappy.common.Week;

public class MainActivity
    extends FragmentActivity
    implements Week.Handler
{
    private static final String TAG = MainActivity.class.getName();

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
        setContentView(R.layout.activity_main);

        // create week (and start its query)
        Week week = new Week(getApplicationContext(), GetTodayStart(), this);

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

    public void Process(Day[] days)
    {
        for(int dayIndex = 0; dayIndex < 7; ++dayIndex)
        {
            View dayView = findViewById(mDayViewIds[dayIndex]);
            Day day = days[dayIndex];

            TextView dowText = (TextView) dayView.findViewById(R.id.dow);
            dowText.setText(day.mDOW);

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
