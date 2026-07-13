package com.mappy.calendar.application;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.net.Uri;
import android.provider.CalendarContract;
import android.os.Bundle;

import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;

import java.text.DateFormatSymbols;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

import com.mappy.calendar.util.CalendarPreferences;
import com.mappy.calendar.util.Colors;
import com.mappy.loglib.FLogger;
import com.mappy.calendar.R;
import com.mappy.calendar.util.CalendarChangedHook;
import com.mappy.calendar.util.Event;
import com.mappy.calendar.util.Refresh;
import com.mappy.calendar.common.PermissionsRequiringActivity;
import com.mappy.calendar.util.Day;
import com.mappy.calendar.util.Week;
import com.mappy.calendar.common.Resurrector;

interface EventClickedHandler
{
    void OnEventClicked(Event event);
}

public class CalendarActivity
    extends PermissionsRequiringActivity
    implements PermissionsRequiringActivity.Callback, Week.Handler, Refresh.Callback, CalendarChangedHook.Callback, EventClickedHandler, DialogInterface.OnDismissListener
{
    private static final String TAG = "Calendar.Activity";
    private static final int ACTIVITY_RESULT_CLICK_EVENT = 2000;
    private static final int ACTIVITY_RESULT_OPEN_CALENDAR = 3000;
    private static final int ACTIVITY_RESULT_CHOSEN_ACCOUNT = 4000;
    private static final int ACTIVITY_RESULT_PREFERENCES = 5000;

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

        //
        FLogger.Init(this);
        FLogger.Log(TAG, "onCreate");

        SetOrientation(getResources().getConfiguration().orientation);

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

    // >> month view
    Calendar mCalendarStart;
    CalendarMonthDayAdapter mMonthDayAdapter = null;
    boolean mLandscape;

    @Override
    public void onConfigurationChanged(Configuration newConfiguration)
    {
        super.onConfigurationChanged(newConfiguration);

        SetOrientation(newConfiguration.orientation);
    }

    void SetOrientation(int orientation)
    {
        // afaics we can localise (lol) our us/uk issues here
        // - month view is the only place where days aren't shown relative to the current day
        //   so this is the main place we have to deal with 'start day' problems
        // - technically StartWeekQuery() also maps from Calendar.DAY_OF_WEEK to the 'dow' index,
        //   written to Day.mDOW, which is then used in Colors.java lookups.
        //   for a pretty rainbow you'd want the first day which appears here to be red,
        //   but surely mondays are always red because garfield ;P
        int androidFirstDayOfWeek = 1; // Calendar.DAY_OF_WEEK is insane: 0=invalid, Calendar.SUNDAY=1, Calendar.MONDAY=2
        int dowOffset = Calendar.getInstance().getFirstDayOfWeek() - androidFirstDayOfWeek; // dowOffset = 1 for UK (week starts monday), 0 for US (week starts sunday)

        Calendar startDate = Week.GetTodayStart();
        int todayMonth = startDate.get(Calendar.MONTH);
        startDate.set(Calendar.DAY_OF_WEEK, androidFirstDayOfWeek + dowOffset);
        while (startDate.get(Calendar.DAY_OF_MONTH) > 1 && todayMonth == startDate.get(Calendar.MONTH))
            startDate.add(Calendar.DAY_OF_MONTH, -7);
        mCalendarStart = startDate;

        mLandscape = (orientation == Configuration.ORIENTATION_LANDSCAPE);
        if (mLandscape)
        {
            setContentView(R.layout.act_month);

            String[] shortWeekdays = new DateFormatSymbols().getShortWeekdays();
            ArrayList<String> dayNames = new ArrayList<>();
            for(int i = 0; i < 7; ++i)
                dayNames.add(shortWeekdays[ ((i + dowOffset) % 7) + androidFirstDayOfWeek].toUpperCase());

            GridView dows = findViewById(R.id.month_dow);
            dows.setAdapter(new CalendarMonthDOWAdapter(this, R.layout.act_month_listitem_dow, getLayoutInflater(), dayNames));

            GridView days = findViewById(R.id.month_days);
            days.setAdapter(mMonthDayAdapter = new CalendarMonthDayAdapter(this, R.layout.act_month_listitem_day, getLayoutInflater(), days, startDate));
            CalendarActivity thisActivity = this;
            days.setOnItemClickListener(new AdapterView.OnItemClickListener()
            {
                @Override
                public void onItemClick(AdapterView<?> parent, View view, int position, long id)
                {
                    CloseDayDialog();
                    Day day = mMonthDayAdapter.getDayForPosition(position);
                    mDayDialog = new CalendarMonthPopup(thisActivity, day);
                    mDayDialog.setOnDismissListener(thisActivity);
                    mDayDialog.show();
                }
            });
        }
        else
        {
            setContentView(R.layout.act_week);

            // toolbar
            Toolbar toolbar = findViewById(R.id.act_week_toolbar);
            setSupportActionBar(toolbar);
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
    }

    CalendarMonthPopup mDayDialog = null;

    void CloseDayDialog()
    {
        if (mDayDialog != null)
        {
            mDayDialog.dismiss();
            mDayDialog = null;
        }
    }

    @Override
    public void onDismiss(DialogInterface dialog)
    {
        // note: we get an error when we dismiss by clicking outside the dialog,
        // per https://stackoverflow.com/a/45307835
        // implication is this can't be fixed
        mDayDialog = null;
    }
    // << month view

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

        WindowManager.LayoutParams params = getWindow().getAttributes();
        //Log.d(TAG, "current brightness: " + params.screenBrightness);
        if (CalendarPreferences.GetActivityBrightnessEnable(this))
            params.screenBrightness = CalendarPreferences.GetActivityBrightnessValue(this);
        else
            params.screenBrightness = -1.0f; // no override
        getWindow().setAttributes(params);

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
                startActivityForResult(intent,  ACTIVITY_RESULT_PREFERENCES);
                return true;
        }

        return super.onOptionsItemSelected(item);
    }

    // PermissionsRequiringActivity.Callback
    public void OnResult(String[] permissions, boolean success)
    {
        if (Arrays.equals(permissions, readCalendarPermissions))
        {
            // note: ignore 'success' and just run anyway
            LetsGo();
        }
        else if (Arrays.equals(permissions, readAccountsPermissions))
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
        boolean alwaysChoose = CalendarPreferences.GetAlwaysChooseAccountsDefault(this);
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

        // legacy values
        Calendar start = Week.GetTodayStart();
        int numDays = Week.DefaultNumDays;
        // since we don't refresh when the orientation changes, stomp the values with those needed by landscape
        start = (Calendar)mCalendarStart.clone();
        numDays = CalendarMonthDayAdapter.GetNumDays();

        // create week (and start its query)
        List<String> disabledCalendars = CalendarPreferences.GetDisabledCalendars(this);
        Week week = new Week(getApplicationContext(), "ACT", start, numDays, disabledCalendars, this);

        // install click handler
        if (mLandscape)
        {
        }
        else
        {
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
    }

    // Week.Handler
    public void Process(Day[] days, boolean valid)
    {
        // cruft to workaround existing use of static lists
        ArrayList<Day> activityDays = new ArrayList<>(Arrays.asList(days));

        // sort each day's events by start time
        for(Day day : activityDays)
        {
            Collections.sort(day.mEvents, (Event a, Event b) ->
                {
                    return Long.compare(a.mStart, b.mStart);
                }
            );
        }

        if (mLandscape)
        {
            mMonthDayAdapter.setDays(activityDays);

            if (mDayDialog != null)
                mDayDialog.Refresh(activityDays);
        }
        else
        {
            // filter to the week
            long weekStartMS = Week.GetTodayStart().getTimeInMillis();
            int weekLength = Week.DefaultNumDays;
            while (activityDays.size() > 0 && activityDays.get(0).mStart < weekStartMS)
                activityDays.remove(0);
            while (activityDays.size() > weekLength)
                activityDays.remove(weekLength);

            // set list adapter
            ListView daysList = findViewById(R.id.act_week_days);
            daysList.setAdapter(new WeekAdapter(this, R.layout.act_week_day, this, getLayoutInflater(), daysList, activityDays));
        }

        // force a widget update, for cases where we've manually refreshed in the activity,
        // got results, and we'd like to see that reflected on the widget immediately
        // rather than waiting for the next ACTION_PROVIDER_CHANGED
        Resurrector.ResurrectWidgets(this);
    }

    static class WeekAdapter extends ArrayAdapter<Day>
    {
        static class ViewHolder
        {
            ViewHolder(View parent)
            {
                mBubble = parent.findViewById(R.id.act_day_bubble);
                mDowText = parent.findViewById(R.id.act_day_dow);
                mDomText = parent.findViewById(R.id.act_day_dom);
                mEventsList = parent.findViewById(R.id.act_day_events);
            }

            public LinearLayout mBubble;
            public TextView     mDowText;
            public TextView     mDomText;
            public ListView     mEventsList;
        }

        public WeekAdapter(@NonNull Context context, int resource, EventClickedHandler eventClickedHandler, LayoutInflater inflater, ListView listView, ArrayList<Day> days)
        {
            super(context, resource, days);
            mEventClickedHandler = eventClickedHandler;
            mLayoutInflater = inflater;
            mDayListView = listView;
        }

        @Override
        public View getView(int position, View view, ViewGroup parent)
        {
            Day day = getItem(position);

            ViewHolder holder;
            if (view == null)
            {
                view = mLayoutInflater.inflate(R.layout.act_week_day, parent, false);

                holder = new ViewHolder(view);
                view.setTag(holder);

                holder.mEventsList.setAdapter(new DayAdapter(
                        getContext(),
                        R.layout.act_week_day_event,
                        mEventClickedHandler, mLayoutInflater,
                        holder.mEventsList, day));
            }
            else
                holder = (ViewHolder)view.getTag();

            @ColorRes int color = Colors.GetDOWColor(getContext(), day.mDOW);
            ColorStateList colorStateList = ContextCompat.getColorStateList(getContext(), color);
            holder.mBubble.setBackgroundTintList(colorStateList);
            DayAdapter dayAdapter = (DayAdapter)holder.mEventsList.getAdapter();
            dayAdapter.SetColorStateList(colorStateList);
            dayAdapter.notifyDataSetChanged();

            holder.mDowText.setText(day.mDOWString);

            String domString = Integer.toString(day.mDOM);
            holder.mDomText.setText(domString);

            // queue for when we have children
            ListView eventsList = holder.mEventsList;
            eventsList.post(new Runnable()
            {
                @Override
                public void run()
                {
                    mHolders[position] = holder;

                    Resize();
                }
            });

            return view;
        }

        // the fitting algorithm here isn't perfect by any means, but it's acceptable.
        // i'd prefer something like this https://www.youtube.com/watch?v=by9lQvpvMIc&t=1602s
        // but i have a feeling android's constraint layout should do this and i'm missing something
        void Resize()
        {
            // have we visited all items (and they were all visible)
            for(ViewHolder holder : mHolders)
                if (holder == null)
                    return;

            // calculate minimum usable dayHeight[]
            int[] dayHeight = new int[MaxHolders];
            int allDaysHeight = 0;
            for(int i = 0; i < MaxHolders; ++i)
            {
                ViewHolder holder = mHolders[i];

                // calculate height of all events for this day
                ListView eventsList = holder.mEventsList;
                int dividerHeight = eventsList.getDividerHeight();
                int totalHeight = 0;
                if (eventsList.getChildCount() > 0)
                {
                    // read the height of the first line and multiply, as the first very likely to be valid.
                    // subsequent lines may be cropped, so we can't guarantee we can read their height.
                    // note i've set android:maxLines=1 on our TextView as otherwise the maths would break
                    // when text is wrapped onto other lines
                    View child = eventsList.getChildAt(0);
                    totalHeight = eventsList.getCount() * child.getHeight();
                    totalHeight += (eventsList.getCount() - 1) * dividerHeight;
                }

                // store it
                dayHeight[i] = Math.max(holder.mBubble.getHeight(), totalHeight);

                allDaysHeight += dayHeight[i];
            }
            allDaysHeight += (MaxHolders - 1) * mDayListView.getDividerHeight();

            boolean[] canExpand = new boolean[MaxHolders];
            boolean willExpand = false;
            int boostedHeight = 0;

            // calculate available area (ie. discarding space used by dividers)
            int windowHeight = mDayListView.getHeight();
            windowHeight -= mDayListView.getDividerHeight() * (mDayListView.getChildCount() - 1);

            if (allDaysHeight <= windowHeight)
            {
                // calculate boost threshold
                int minBoostHeight = windowHeight / mDayListView.getChildCount();

                // how many need expanding, how much area is off-limits
                canExpand = new boolean[MaxHolders];

                int numToExpand = 0;
                int unboostableArea = 0;
                for (int i = 0; i < MaxHolders; ++i) {
                    canExpand[i] = (dayHeight[i] < minBoostHeight);
                    if (canExpand[i])
                        numToExpand++;
                    else
                        unboostableArea += dayHeight[i];
                }

                // calculate a size for any items which should be boosted
                willExpand = (numToExpand > 0);

                int totalBoostableArea = windowHeight - unboostableArea;
                if (numToExpand > 0)
                    boostedHeight = totalBoostableArea / numToExpand;
            }

            // apply boost
            for(int i = 0; i < MaxHolders; ++i)
            {
                ViewHolder holder = mHolders[i];

                ListView eventsList = holder.mEventsList;
                int totalHeight;
                if (willExpand && canExpand[i])
                    totalHeight = boostedHeight;
                else
                    totalHeight = dayHeight[i];

                //Log.d(TAG, "count:" + eventsList.getChildCount() + " bubbleHeight:" + cachedDay.mBubble.getHeight() + " -> " + totalHeight);
                ViewGroup.LayoutParams layoutParams = eventsList.getLayoutParams();
                layoutParams.height = totalHeight;
                eventsList.setLayoutParams(layoutParams);
            }
        }

        final LayoutInflater mLayoutInflater;
        final EventClickedHandler mEventClickedHandler;
        final ListView mDayListView;

        final int MaxHolders = 7;
        ViewHolder[] mHolders = new ViewHolder[MaxHolders];
    }

    static class DayAdapter extends ArrayAdapter<Event> implements AdapterView.OnItemClickListener
    {
        public DayAdapter(@NonNull Context context, int resource, EventClickedHandler eventClickedHandler, LayoutInflater inflater, ListView listView, Day day)
        {
            super(context, resource, day.mEvents);

            mEventClickedHandler = eventClickedHandler;
            mLayoutInflater = inflater;

            mDay = day;
            listView.setOnItemClickListener(this);
        }

        void SetColorStateList(ColorStateList colorStateList)
        {
            mColorStateList = colorStateList;
        }

        @Override
        public View getView(int position, View view, ViewGroup parent)
        {
            View eventView = mLayoutInflater.inflate(R.layout.act_week_day_event, parent, false);
            Event event = getItem(position);

            LinearLayout container = eventView.findViewById(R.id.act_event_container);
            container.setBackgroundTintList(mColorStateList);

            TextView timeText = eventView.findViewById(R.id.act_event_time);
            boolean showRange = false;
            timeText.setText(mDay.DescribeEvent(mLayoutInflater.getContext(), event, showRange));
            Day.PadTextViewTime(timeText, showRange);

            TextView rowText = eventView.findViewById(R.id.act_event_title);
            rowText.setHint("");
            rowText.setText(event.mTitle);

            return eventView;
        }

        @Override
        public void onItemClick(AdapterView<?> adapterView, View view, int position, long id)
        {
            Event event = getItem(position);
            mEventClickedHandler.OnEventClicked(event);
        }

        final LayoutInflater mLayoutInflater;
        final EventClickedHandler mEventClickedHandler;
        final Day mDay;
        ColorStateList mColorStateList;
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
    public void OnEventClicked(Event event)
    {
        Log.d(TAG, "click: " + event.mTitle);

        // https://developer.android.com/identity/providers/calendar-provider#intent-view
        Uri uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.mID);
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setData(uri);
        startActivityForResult(intent, ACTIVITY_RESULT_CLICK_EVENT);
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
            case ACTIVITY_RESULT_PREFERENCES:
                ListView daysList = findViewById(R.id.act_week_days);
                WeekAdapter adapter = (WeekAdapter)daysList.getAdapter();
                adapter.notifyDataSetChanged();
                break;
        }
    }
}
