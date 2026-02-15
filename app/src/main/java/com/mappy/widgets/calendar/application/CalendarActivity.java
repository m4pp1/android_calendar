package com.mappy.widgets.calendar.application;

import android.Manifest;
import android.accounts.Account;
import android.accounts.AccountManager;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Handler;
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
    private static final int ACTIVITY_RESULT_CLICK_EVENT = 2000;
    private static final int ACTIVITY_RESULT_OPEN_CALENDAR = 3000;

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

        StartRequestingPermissions(readCalendarPermissions, this);
    }

    @Override
    protected void onDestroy()
    {
        super.onDestroy();
        CancelAnyMonitor();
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
                RefreshCalendars();
            // else: we already showed a message
        }
        else
        {
            // fallback: during debugging i've requested multiple permissions and not got identical array results
            Log.d(TAG, "callback for unexpected permissions: " + Arrays.toString(permissions));
        }
    }

    private static class SyncMonitor implements Runnable
    {
        public SyncMonitor(CalendarActivity activity, String authority, ArrayList<Account> accounts)
        {
            mActivity = activity;
            mAuthority = authority;
            mWaitingAccounts = accounts;

            AlertDialog.Builder builder = new AlertDialog.Builder(activity);
            builder.setMessage("Synchronising ...");
            builder.setNegativeButton("Cancel", (dialog, which) -> { Cancel(); } );
            builder.setOnCancelListener(dialog ->                      { Cancel(); } );
            mDialog = builder.create();
            mDialog.show();

            mHandler = new Handler();
            RequeueTimer();
        }

        @Override
        public void run()
        {
            ArrayList<Account> removeAccounts = new ArrayList<>();
            int numPending = 0, numActive = 0;
            for (Account account : mWaitingAccounts)
            {
                if (ContentResolver.isSyncPending(account, mAuthority))
                    numPending++;
                else if (ContentResolver.isSyncActive(account, mAuthority))
                    numActive++;
                else
                    removeAccounts.add(account);
            }

            for (Account account : removeAccounts)
                mWaitingAccounts.remove(account);

            if (numPending == 0 && numActive == 0)
            {
                Completed(true);
            }
            else
            {
                String status = "";

                if (numPending > 0)
                    status += numPending + " pending";

                if (numActive > 0)
                {
                    if (status.length() > 0)
                        status += " ";
                    status += numActive + " active";
                }

                mDialog.setMessage("Synchronising ...\n" + status);
                Log.d(TAG, status);

                RequeueTimer();
            }
        }

        public void Cancel()
        {
            Completed(false);
        }

        void Completed(boolean success)
        {
            for(Account account : mWaitingAccounts)
                ContentResolver.cancelSync(account, mAuthority);
            mWaitingAccounts.clear();

            mHandler.removeCallbacks(this);
            mDialog.dismiss();

            mActivity.SyncMonitorCompleted(success);
        }

        void RequeueTimer()
        {
            mHandler.postDelayed(this, 500);
        }

        CalendarActivity mActivity;
        String mAuthority;
        ArrayList<Account> mWaitingAccounts;

        Handler mHandler;
        AlertDialog mDialog;
    };

    SyncMonitor mMonitor = null;
    private void CancelAnyMonitor()
    {
        if (mMonitor != null)
        {
            mMonitor.Cancel();
            mMonitor = null;
        }
    }

    public void SyncMonitorCompleted(boolean success)
    {
        mMonitor = null;

        if (success)
            LetsGo();
    }

    private void RefreshCalendars()
    {
        // - refreshing: https://stackoverflow.com/a/38833951
        // - getAccounts() returning empty: https://stackoverflow.com/a/49894280
        //   note that you need READ_CONTACTS not GET_ACCOUNTS
        // - progress: https://stackoverflow.com/questions/8227429/android-how-to-get-notified-when-sync-finishes-when-requesting-a-sync-with-co
        //   or https://stackoverflow.com/questions/9433674/get-notified-when-requestsync-function-completed
        //   this also needs READ_SYNC_STATS in your manifest (but you'd don't need to check/request it.
        //   i got callbacks to SyncStatusObserver at all, but if i check pending and active status
        //   i can see it go through those states
        //   clearly a blocking approach is not ideal, but it's a start
        // these things looked like they should be possible but didn't appear to work
        // - AccountManager.get(this).getAccountsByType() with variously
        //   CalendarContract.AUTHORITY, CalendarContract.Calendars.CONTENT_URI.getAuthority()
        //   AccountManager.get(this).getAccountsByType(CalendarAuthority)
        // - instead of calling getAccounts() which needs an additional (imo weirdly broad)
        //   permission, i think you should be able to iterate calendars per Week.IterateCalendars
        //   and the key CalendarContract.Calendars.OWNER_ACCOUNT.
        //   then 'new'-ing an Account from <an authority> and that account, these look the same
        //   but afaics it doesn't work
        {
            String authority = CalendarContract.AUTHORITY;
            ArrayList<Account> accounts = new ArrayList<>(Arrays.asList(AccountManager.get(this).getAccounts()));

            for (Account account : accounts) {
                Log.d(TAG, "Refreshing calendars for: " + account);

                Bundle extras = new Bundle();
                extras.putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true);
                extras.putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true); // new
                ContentResolver.requestSync(account, authority, extras);
            }

            CancelAnyMonitor();
            mMonitor = new SyncMonitor(this, authority, accounts);
        }
    }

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
                    if (a.start < b.start)
                        return -1;
                    else if (a.start > b.start)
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
            if (event.allDay)
                timeText.setText(R.string.act_all_day);
            else
            {
                // to debug the below issue you can add 'dd ' to the start of the format string
                SimpleDateFormat format = new SimpleDateFormat("HH:mm");
                long start = event.start;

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

        ColorStateList mColorStateList;

        @Override
        public void onItemClick(AdapterView<?> adapterView, View view, int position, long id)
        {
            DayEvent event = getItem(position);
            Log.d(TAG, "click: " + event.title);

            // https://developer.android.com/identity/providers/calendar-provider#intent-view
            Uri uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id);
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
                StartRequestingPermissions(readCalendarPermissions, this);
                break;
        }
    }
}
