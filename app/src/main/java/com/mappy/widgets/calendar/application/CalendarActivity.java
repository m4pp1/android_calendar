package com.mappy.widgets.calendar.application;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.CalendarContract;
import android.os.Bundle;

import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.SubMenu;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

import com.google.android.material.navigation.NavigationView;
import com.mappy.widgets.R;
import com.mappy.widgets.calendar.util.DayEvent;
import com.mappy.widgets.common.PermissionsRequiringActivity;
import com.mappy.widgets.calendar.util.Day;
import com.mappy.widgets.calendar.util.Week;
import com.mappy.widgets.common.Preferences;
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

        // toolbar
        Toolbar toolbar = findViewById(R.id.act_week_toolbar);
        setSupportActionBar(toolbar);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        // kick everything off
        String[] calendarPermissions = { Manifest.permission.READ_CALENDAR };
        StartRequestingPermissions(calendarPermissions, this);

        // since this is the launch activity, we can resurrect our widgets here too
        // as they get stomped each time we run the debugger
        Resurrector.ResurrectWidgets(this);
    }

    // toolbar
    @Override
    public boolean onSupportNavigateUp()
    {
        onBackPressed();
        return true;
    }

    // overflow menu
    @Override
    public boolean onCreateOptionsMenu(Menu menu)
    {
        getMenuInflater().inflate(R.menu.activity_overflow, menu);
        return true;
    }

    // overflow menu
    @Override
    public boolean onOptionsItemSelected(MenuItem item)
    {
        switch(item.getItemId())
        {
            case R.id.actions_main_preferences:
                Intent intent = new Intent(this, PreferencesActivity.class);
                startActivity(intent);
                return true;
        }

        return super.onOptionsItemSelected(item);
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
        List<String> disabledCalendars = Preferences.GetDisabledCalendars(this);
        Week week = new Week(getApplicationContext(), Week.GetTodayStart(), disabledCalendars, this);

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
                DayEvent dayEvent = dayIn.mRows[rowIndex];
                if (dayEvent != null)
                    dayOut.mEvents.add(dayEvent);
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
        ArrayList<DayEvent> mEvents = new ArrayList<>();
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

    class DayAdapter extends ArrayAdapter<DayEvent>
    {
        public DayAdapter(@NonNull Context context, int resource, ArrayList<DayEvent> events)
        {
            super(context, resource, events);
        }

        @Override
        public View getView(int position, View view, ViewGroup parent)
        {
            View eventView = getLayoutInflater().inflate(R.layout.act_event, null);

            DayEvent event = getItem(position);

            TextView timeText = eventView.findViewById(R.id.act_event_time);
            if (event.allDay)
                timeText.setText(R.string.act_all_day);
            else
            {
                SimpleDateFormat format = new SimpleDateFormat("HH:mm");
                Date date = new Date(event.start);
                timeText.setText(format.format(date));
            }

            TextView rowText = eventView.findViewById(R.id.act_event_title);
            rowText.setHint("");
            rowText.setText(event.title);

            // clunky mechanism of setting width to theoretical 'worst case'
            String text = getResources().getString(R.string.act_all_day);
            android.graphics.Paint paint = timeText.getPaint();
            int widthPixels = Math.round(paint.measureText(text));
            ViewGroup.LayoutParams layoutParams = timeText.getLayoutParams();
            layoutParams.width = (int) (widthPixels);
            timeText.setLayoutParams(layoutParams);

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
