package com.mappy.widgets.calendar.application;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.provider.CalendarContract;
import android.os.Bundle;

import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import com.mappy.loglib.FLogger;
import com.mappy.widgets.R;
import com.mappy.widgets.calendar.util.CalendarChangedHook;
import com.mappy.widgets.calendar.util.DayEvent;
import com.mappy.widgets.calendar.util.Refresh;
import com.mappy.widgets.common.PermissionsRequiringActivity;
import com.mappy.widgets.calendar.util.Day;
import com.mappy.widgets.calendar.util.Week;
import com.mappy.widgets.common.Preferences;
import com.mappy.widgets.common.Resurrector;

public class CalendarActivity
    extends PermissionsRequiringActivity
    implements PermissionsRequiringActivity.Callback, Week.Handler, Refresh.Callback, CalendarChangedHook.Callback
{
    private static final String TAG = "Calendar.Activity";
    private static final int ACTIVITY_RESULT_CLICK_EVENT = 2000;
    private static final int ACTIVITY_RESULT_OPEN_CALENDAR = 3000;
    private static final int ACTIVITY_RESULT_CHOSEN_ACCOUNT = 4000;

    // see "option"s in Refresh.java
    public enum EEnumAccountsMethod {
        ENUM_ACCOUNTS_CHOOSE_FROM_GMS_POPUP,
        ENUM_ACCOUNTS_WITH_READ_ACCOUNTS_PERMISSION,
    };
    public static final EEnumAccountsMethod EnumAccountsMethod = EEnumAccountsMethod.ENUM_ACCOUNTS_CHOOSE_FROM_GMS_POPUP;

    private static final String[] readCalendarPermissions = { Manifest.permission.READ_CALENDAR };
    private static final String[] readAccountsPermissions = { Manifest.permission.READ_CONTACTS };

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.act_week);

        //
        FLogger.Init(this);
        FLogger.Log(TAG, "onCreate");

        // toolbar
        Toolbar toolbar = findViewById(R.id.act_week_toolbar);
        setSupportActionBar(toolbar);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        // since this is the launch activity, we can resurrect our widgets here too
        // as they get stomped each time we run the debugger
        Resurrector.ResurrectWidgets(this);

        // hook global notify
        CalendarChangedHook.Subscribe(this);

        StartRequestingPermissions(readCalendarPermissions, this);
    }

    @Override
    protected void onDestroy()
    {
        super.onDestroy();
        CalendarChangedHook.Unsubscribe(this);
        CancelAnyRefresh();
    }

    // CalendarChangedHook.Callback
    @Override
    public void OnCalendarChanged()
    {
        if (mPaused)
        {
            FLogger.Log(TAG, "onCalendarChanged: paused. queue refresh");

            mResumeNeedsRefresh = true;
        }
        else
        {
            if (mRefresh == null)
            {
                FLogger.Log(TAG, "onCalendarChanged: active. refresh now");
                StartRequestingPermissions(readCalendarPermissions, this);
            }
            else
            {
                FLogger.Log(TAG, "onCalendarChanged: already refreshing");
            }
        }
    }

    //
    boolean mResumeNeedsRefresh = false;
    boolean mPaused = false;

    @Override
    public void onBackPressed()
    {
        super.onBackPressed();
        mResumeNeedsRefresh = true;
    }

    @Override
    public void onPause()
    {
        super.onPause();
        mPaused = true;
    }

    @Override
    public void onResume()
    {
        super.onResume();
        mPaused = false;

        if (mResumeNeedsRefresh)
        {
            mResumeNeedsRefresh = false;

            StartRequestingPermissions(readCalendarPermissions, this);
        }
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
            case R.id.action_refresh:
                if (EnumAccountsMethod == EEnumAccountsMethod.ENUM_ACCOUNTS_CHOOSE_FROM_GMS_POPUP)
                    ChooseCalendar();
                else if (EnumAccountsMethod == EEnumAccountsMethod.ENUM_ACCOUNTS_WITH_READ_ACCOUNTS_PERMISSION)
                    StartRequestingPermissions(readAccountsPermissions, this);
                return true;
            case R.id.action_preferences:
                Intent intent = new Intent(this, PreferencesActivity.class);
                startActivity(intent);
                return true;
        }

        return super.onOptionsItemSelected(item);
    }

    // PermissionsRequiringActivity.Callback
    public void OnResult(String[] permissions, boolean success)
    {
        if (permissions == readCalendarPermissions)
        {
            // note: ignore 'success' and just run anyway
            LetsGo();
        }
        else if (permissions[0].equals(readAccountsPermissions[0])) // comparing the array didn't work, this does FOR NOW
        {
            if (success)
                ReadAccountsPermissionAcquired();
            // else: we already showed a message
        }
        else
        {
            // fallback: during debugging i've requested multiple permissions and not got identical array results
            Log.d(TAG, "callback for unexpected permissions: " + Arrays.toString(permissions));
        }
    }

    // >> refresh
    private void ChooseCalendar()
    {
        boolean alwaysChoose = Preferences.GetAlwaysChooseAccountsDefault(this);
        Intent chooseCalendarIntent = Refresh.CreateIntent(this, alwaysChoose);
        startActivityForResult(chooseCalendarIntent,  ACTIVITY_RESULT_CHOSEN_ACCOUNT);
    }

    private void calendarChosen(@Nullable Bundle bundle)
    {
        CancelAnyRefresh();

        if (bundle == null)
        {
            // clicked cancel
        }
        else
        {
            String accountName = Refresh.GetAccountFilterFromIntent(bundle);
            new Refresh(this, this, accountName);
        }
    }

    private void ReadAccountsPermissionAcquired()
    {
        CancelAnyRefresh();

        new Refresh(this, this, null);
    }

    private void CancelAnyRefresh()
    {
        if (mRefresh != null)
        {
            mRefresh.Cancel();
            mRefresh = null;
        }
    }

    @Override
    public void RefreshCompleted(boolean success)
    {
        mRefresh = null;

        if (success)
            LetsGo();
    }

    Refresh mRefresh = null;
    // <<

    private void LetsGo()
    {
        FLogger.Log(TAG, "LetsGo");

        // create week (and start its query)
        List<String> disabledCalendars = Preferences.GetDisabledCalendars(this);
        Week week = new Week(getApplicationContext(), "ACT", Week.GetTodayStart(), disabledCalendars, this);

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
    public void Process(Day[] days, boolean valid)
    {
        // cruft to workaround existing use of static lists
        ArrayList<ActivityDay> activityDays = new ArrayList<>();
        for(int dayIndex = 0; dayIndex < 7; ++dayIndex)
        {
            Day dayIn = days[dayIndex];
            ActivityDay dayOut = new ActivityDay();
            dayOut.mStart = dayIn.mStart;
            dayOut.mEnd = dayIn.mEnd;
            dayOut.mDOW = dayIn.mDOW;
            dayOut.mDOWString = dayIn.mDOWString;
            dayOut.mDOMString = Integer.toString(dayIn.mDOM);

            for(int rowIndex = 0; rowIndex < Day.NumRows; ++rowIndex)
            {
                DayEvent dayEvent = dayIn.mRows[rowIndex];
                if (dayEvent != null)
                    dayOut.mEvents.add(dayEvent);
            }

            Collections.sort(dayOut.mEvents, (DayEvent a, DayEvent b) ->
                {
                    if (a.mStart < b.mStart)
                        return -1;
                    else if (a.mStart > b.mStart)
                        return 1;
                    else
                        return 0;
                }
            );

            activityDays.add(dayOut);
        }

        // set list adapter
        ListView daysList = findViewById(R.id.act_week_days);
        daysList.setAdapter(new WeekAdapter(this, R.layout.act_week_day, daysList, activityDays));

        // force a widget update, for cases where we've manually refreshed in the activity,
        // got results, and we'd like to see that reflected on the widget immediately
        // rather than waiting for the next ACTION_PROVIDER_CHANGED
        Resurrector.ResurrectWidgets(this);
    }

    static class ActivityDay
    {
        int mDOW;
        long mStart, mEnd;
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
        public WeekAdapter(@NonNull Context context, int resource, ListView listView, ArrayList<ActivityDay> days)
        {
            super(context, resource, days);
            mDayListView = listView;
        }

        @Override
        public View getView(int position, View view, ViewGroup parent)
        {
            View dayView = getLayoutInflater().inflate(R.layout.act_week_day, parent, false);
            ActivityDay day = getItem(position);

            ColorStateList colorStateList = ContextCompat.getColorStateList(getContext(), ColorIDs[day.mDOW]);
            LinearLayout bubble = dayView.findViewById(R.id.act_day_bubble);
            bubble.setBackgroundTintList(colorStateList);

            TextView dowText = dayView.findViewById(R.id.act_day_dow);
            dowText.setText(day.mDOWString);

            TextView domText = dayView.findViewById(R.id.act_day_dom);
            domText.setText(day.mDOMString);

            ListView eventsList = dayView.findViewById(R.id.act_day_events);
            eventsList.setAdapter(new DayAdapter(getContext(), R.layout.act_week_day_event, eventsList, day, colorStateList));

            // queue for when we have children
            eventsList.post(new Runnable()
            {
                @Override
                public void run()
                {
                    // calculate height of all events for this day
                    int dividerHeight = eventsList.getDividerHeight();
                    int totalHeight = 0;
                    if (eventsList.getChildCount() > 0)
                    {
                        View child = eventsList.getChildAt(0);
                        totalHeight = eventsList.getCount() * child.getHeight();
                        totalHeight += + (eventsList.getCount() - 1) * dividerHeight;
                    }

                    // store it
                    CachedDay cachedDay = new CachedDay();
                    cachedDay.mBubble = bubble;
                    cachedDay.mEventsListView = eventsList;
                    cachedDay.mHeight = Math.max(bubble.getHeight(), totalHeight);
                    mCachedDays[position] = cachedDay;

                    // call main class
                    Resize();
                }
            });

            return dayView;
        }

        void Resize()
        {
            int windowHeight = mDayListView.getHeight();
            windowHeight -= mDayListView.getDividerHeight() * (mDayListView.getChildCount() - 1);

            int minBoostHeight = windowHeight / mDayListView.getChildCount();

            // have we visited all items (and they were all visible)
            boolean canExpand = true;
            for(CachedDay cachedDay : mCachedDays)
                if (cachedDay == null)
                    canExpand = false;

            // how many need expanding, how much area is off-limits
            int numToExpand = 0;
            int unboostableArea = 0;
            for(CachedDay cachedDay : mCachedDays)
                if (cachedDay != null)
                    if (cachedDay.mHeight < minBoostHeight)
                        numToExpand++;
                    else
                        unboostableArea += cachedDay.mHeight;

            // calculate a size for any items which should be boosted
            int totalBoostableArea = windowHeight - unboostableArea;
            int boostedHeight = 0;
            if (numToExpand > 0)
                boostedHeight = totalBoostableArea / numToExpand;

            // apply boost
            for(CachedDay cachedDay : mCachedDays)
            {
                if (cachedDay != null)
                {
                    ListView eventsList = cachedDay.mEventsListView;
                    int totalHeight = cachedDay.mHeight;
                    if (boostedHeight > 0 && cachedDay.mHeight < minBoostHeight)
                        totalHeight = boostedHeight;

                    ViewGroup.LayoutParams layoutParams = eventsList.getLayoutParams();
                    layoutParams.height = totalHeight;
                    //Log.d(TAG, "count:" + eventsList.getChildCount() + " totalHeight:" + totalHeight + " bubbleHeight:" + bubble.getHeight() + " -> " + layoutParams.height);
                    eventsList.setLayoutParams(layoutParams);
                }
            }
        }

        class CachedDay
        {
            int mHeight = 0;
            LinearLayout mBubble;
            ListView mEventsListView;
        };

        ListView mDayListView;
        CachedDay[] mCachedDays = new CachedDay[7];
    }

    class DayAdapter extends ArrayAdapter<DayEvent> implements AdapterView.OnItemClickListener
    {
        public DayAdapter(@NonNull Context context, int resource, ListView listView, ActivityDay day, ColorStateList colorStateList)
        {
            super(context, resource, day.mEvents);
            mDay = day;
            mColorStateList = colorStateList;
            listView.setOnItemClickListener(this);
        }

        @Override
        public View getView(int position, View view, ViewGroup parent)
        {
            View eventView = getLayoutInflater().inflate(R.layout.act_week_day_event, parent, false);
            DayEvent event = getItem(position);

            LinearLayout container = eventView.findViewById(R.id.act_event_container);
            container.setBackgroundTintList(mColorStateList);

            TextView timeText = eventView.findViewById(R.id.act_event_time);
            if (event.mAllDay)
                timeText.setText(R.string.act_all_day);
            else
            {
                // to debug the below issue you can add 'dd ' to the start of the format string
                SimpleDateFormat format = new SimpleDateFormat("HH:mm");
                long start = event.mStart;

                // if the event starts before the start of our day,
                // since we only show the start time,
                // it's confusing if we show the time it started on that previous day
                // so just show the start of today
                if (start < mDay.mStart)
                    start = mDay.mStart;

                Date date = new Date(start);
                timeText.setText(format.format(date));
            }

            TextView rowText = eventView.findViewById(R.id.act_event_title);
            rowText.setHint("");
            rowText.setText(event.mTitle);

            // clunky mechanism of setting width to theoretical 'worst case'
            String text = getResources().getString(R.string.act_all_day);
            android.graphics.Paint paint = timeText.getPaint();
            int widthPixels = Math.round(paint.measureText(text));
            ViewGroup.LayoutParams layoutParams = timeText.getLayoutParams();
            layoutParams.width = (int) (widthPixels);
            timeText.setLayoutParams(layoutParams);

            return eventView;
        }

        ColorStateList mColorStateList;

        @Override
        public void onItemClick(AdapterView<?> adapterView, View view, int position, long id)
        {
            DayEvent event = getItem(position);
            Log.d(TAG, "click: " + event.mTitle);

            // https://developer.android.com/identity/providers/calendar-provider#intent-view
            Uri uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.mID);
            Intent intent = new Intent(Intent.ACTION_VIEW)
                    .setData(uri);
            startActivityForResult(intent, ACTIVITY_RESULT_CLICK_EVENT);
        }

        ActivityDay mDay;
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
        startActivityForResult(intent, ACTIVITY_RESULT_OPEN_CALENDAR);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data)
    {
        super.onActivityResult(requestCode, resultCode, data);

        switch(requestCode)
        {
            // these activities could reasonably have changed calendar events
            // so we should start off the events refreshing process
            case ACTIVITY_RESULT_CLICK_EVENT:
            case ACTIVITY_RESULT_OPEN_CALENDAR:
                /* disabling this for now:
                   - this simple refresh never really achieved anything
                   - we have to wait for either CalendarChangedHook.Callback
                     or a manually triggered one, which are both covered now
                    ultimately we can hopefully remove this and the enums
                mResumeNeedsRefresh = true;
                 */
                break;
            case ACTIVITY_RESULT_CHOSEN_ACCOUNT:
                calendarChosen( (data != null) ? data.getExtras() : null);
                break;
        }
    }
}
