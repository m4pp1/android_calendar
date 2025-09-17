package com.mappy.widgets.calendar.application;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.CalendarContract;
import android.os.Bundle;

import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.graphics.drawable.DrawableCompat;

import java.util.ArrayList;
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

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.act_week);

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
        Button root = findViewById(R.id.act_week_launch);
        root.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View view)
            {
                LaunchCalendar();
            }
        });
    }

    // Week.Handler
    public void Process(Day[] days)
    {
        // cruft to workaround existing use of static lists
        ArrayList<ActivityDay> activityDays = new ArrayList<>();
        for(int dayIndex = 0; dayIndex < 7; ++dayIndex)
        {
            Day dayIn = days[dayIndex];
            ActivityDay dayOut = new ActivityDay();
            dayOut.mDOW = dayIn.mDOW;
            dayOut.mDOWString = dayIn.mDOWString;
            dayOut.mDOMString = Integer.toString(dayIn.mDOM);

            for(int rowIndex = 0; rowIndex < Day.NumRows; ++rowIndex)
            {
                String eventName = dayIn.mRows[rowIndex];
                if (eventName != null)
                {
                    ActivityEvent eventOut = new ActivityEvent();

                    eventOut.mName = eventName;

                    dayOut.mEvents.add(eventOut);
                }
            }

            activityDays.add(dayOut);
        }

        // set list adapter
        ListView daysList = findViewById(R.id.act_week_days);
        daysList.setAdapter(new WeekAdapter(this, R.layout.act_day, activityDays));
    }

    static class ActivityDay
    {
        int mDOW;
        String mDOWString;
        String mDOMString;
        ArrayList<ActivityEvent> mEvents = new ArrayList<>();
    };

    static class ActivityEvent
    {
        String mName;
    };

    static int ColorIDs[] =
    {
        R.color.colorDow0,
        R.color.colorDow1,
        R.color.colorDow2,
        R.color.colorDow3,
        R.color.colorDow4,
        R.color.colorDow5,
        R.color.colorDow6,
    };

    class WeekAdapter extends ArrayAdapter<ActivityDay>
    {
        public WeekAdapter(@NonNull Context context, int resource, ArrayList<ActivityDay> days)
        {
            super(context, resource, days);
        }

        @Override
        public View getView(int position, View view, ViewGroup parent)
        {
            View dayView = getLayoutInflater().inflate(R.layout.act_day, null);
            ActivityDay day = getItem(position);

            int tint = getResources().getColor(ColorIDs[day.mDOW], getContext().getTheme());
            Drawable unwrapped = AppCompatResources.getDrawable(getContext(), R.drawable.filled_rounded);
            Drawable wrapped = DrawableCompat.wrap(unwrapped);
            wrapped.setTint(tint);

            LinearLayout bubble = dayView.findViewById(R.id.act_day_bubble);
            bubble.setBackground(wrapped);

            TextView dowText = dayView.findViewById(R.id.act_day_dow);
            dowText.setText(day.mDOWString);

            TextView domText = dayView.findViewById(R.id.act_day_dom);
            domText.setText(day.mDOMString);

            ListView eventsList = dayView.findViewById(R.id.act_day_events);
            eventsList.setAdapter(new DayAdapter(getContext(), R.layout.act_event, day.mEvents));

            return dayView;
        }
    }

    class DayAdapter extends ArrayAdapter<ActivityEvent>
    {
        public DayAdapter(@NonNull Context context, int resource, ArrayList<ActivityEvent> events)
        {
            super(context, resource, events);
        }

        @Override
        public View getView(int position, View view, ViewGroup parent)
        {
            View eventView = getLayoutInflater().inflate(R.layout.act_event, null);

            ActivityEvent event = getItem(position);

            TextView rowText = eventView.findViewById(R.id.act_event_title);
            rowText.setHint("");
            rowText.setText(event.mName);

            return eventView;
        }
    }

    private void LaunchCalendar()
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
