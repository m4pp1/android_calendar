package com.mappy.calendar.application;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.ContentUris;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.provider.CalendarContract;
import android.os.Bundle;

import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.IdRes;
import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;

import java.text.DateFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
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
    MonthDayAdapter mMonthDayAdapter = null;
    boolean mLandscape;

    @Override
    public void onConfigurationChanged(Configuration newConfiguration)
    {
        super.onConfigurationChanged(newConfiguration);

        SetOrientation(newConfiguration.orientation);
    }

    void SetOrientation(int orientation)
    {
        Calendar startDate = Week.GetTodayStart();
        int todayMonth = startDate.get(Calendar.MONTH);
        startDate.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);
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
                dayNames.add(shortWeekdays[ ((i + 1) % 7) + 1].toUpperCase()); // de-americanise indices

            GridView dows = findViewById(R.id.month_dow);
            dows.setAdapter(new MonthDowAdapter(this, R.layout.act_month_listitem_dow, getLayoutInflater(), dayNames));

            GridView days = findViewById(R.id.month_days);
            days.setAdapter(mMonthDayAdapter = new MonthDayAdapter(this, R.layout.act_month_listitem_day, getLayoutInflater(), days, startDate));
            CalendarActivity thisActivity = this;
            days.setOnItemClickListener(new AdapterView.OnItemClickListener()
            {
                @Override
                public void onItemClick(AdapterView<?> parent, View view, int position, long id)
                {
                    CloseDayDialog();
                    Day day = mMonthDayAdapter.getDayForPosition(position);
                    mDayDialog = new DayDialog(thisActivity, day);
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

    static class MonthDowAdapter extends ArrayAdapter<String>
    {
        final Context mContext;
        final LayoutInflater mInflater;
        final @LayoutRes int mResource;

        public MonthDowAdapter(@NonNull Context context, @LayoutRes int resource, LayoutInflater inflater, ArrayList<String> days)
        {
            super(context, resource, days);
            mContext = context;
            mInflater = inflater;
            mResource = resource;
        }

        @Override
        public int getCount()
        {
            return 7;
        }

        @NonNull
        @Override
        public View getView(int position, View view, @NonNull ViewGroup parent)
        {
            String name = getItem(position);

            if (view == null)
                view = mInflater.inflate(mResource, parent, false);

            ViewGroup.LayoutParams layoutParams = view.getLayoutParams();
            layoutParams.height = parent.getHeight();
            view.setLayoutParams(layoutParams);

            @DrawableRes int background = Colors.GetDOWDrawable(mContext, position);
            view.setBackgroundResource(background);

            TextView textView = view.findViewById(R.id.dow);
            textView.setText(name);

            return view;
        }
    };

    static class MonthDayAdapter extends ArrayAdapter<String>
    {
        final LayoutInflater mInflater;
        final @LayoutRes int mResource;
        final GridView mGridView;
        final Calendar mStartDate;
        ArrayList<Day> mDays = null;
        Day mToday = null;

        public MonthDayAdapter(@NonNull Context context, @LayoutRes int resource, LayoutInflater inflater, GridView gridView, Calendar startDate)
        {
            super(context, resource);
            mInflater = inflater;
            mResource = resource;
            mGridView = gridView;
            mStartDate = startDate;
        }

        void setDays(ArrayList<Day> days)
        {
            mDays = days;

            Calendar startOfDay = Week.GetTodayStart();
            mToday = getDayForMS(startOfDay.getTimeInMillis());

            notifyDataSetInvalidated();
        }

        final static int NumRows = 5;

        public static int GetNumDays()
        {
            return NumRows * 7;
        }

        @Override
        public int getCount()
        {
            return GetNumDays();
        }

        public Day getDayForPosition(int position)
        {
            Calendar date = (Calendar) mStartDate.clone();
            date.add(Calendar.DAY_OF_MONTH, position);
            //int domIndex = date.get(Calendar.DAY_OF_MONTH); << no easy way to return this
            long dayMS = date.getTimeInMillis();
            return getDayForMS(dayMS);
        }

        Day getDayForMS(long dayMS)
        {
            if (mDays != null)
                for(Day iterDay : mDays)
                    if (iterDay.mStart == dayMS)
                        return iterDay;

            return null;
        }

        @NonNull
        @Override
        public View getView(int position, View view, @NonNull ViewGroup parent)
        {
            //Day day = getItem(position);
            if (view == null)
                view = mInflater.inflate(mResource, parent, false);

            int parentHeight = mGridView.getHeight();
            parentHeight -= (NumRows - 1) / mGridView.getVerticalSpacing();

            ViewGroup.LayoutParams layoutParams = view.getLayoutParams();
            layoutParams.height = parentHeight / NumRows;
            view.setLayoutParams(layoutParams);

            int domIndex = 0;
            Day day = getDayForPosition( position );
            if (day != null)
                domIndex = day.mDOM;

            TextView dom = view.findViewById(R.id.dom);
            boolean isToday = (day == mToday);
            dom.setText(String.valueOf(/*position*/domIndex));
            dom.setBackgroundResource(R.drawable.filled_rounded_thin);
            dom.setTextColor(isToday ? Color.BLACK : Color.WHITE);
            dom.setBackgroundColor(isToday ? Color.WHITE : 0);

            @IdRes int[] resId = {
                R.id.event1,
                R.id.event2,
                R.id.event3
            };
            for(int i = 0; i < 3; ++i)
            {
                String name = "";
                int backgroundColor = 0; // i suspect 0 isn't opaque, which i think is ok
                int textColor = Color.WHITE;

                /*if (position % 3 == 0)
                {
                    text1 = "poo";
                    text2 = "wab";
                    text3 = "yay";
                }*/

                if (day != null)
                {
                    Event event = day.mRows[i];
                    if (event != null)
                    {
                        name = event.mTitle;
                        backgroundColor = event.mColor;
                    }
                }

                float[] hsv = new float[3];
                Color.colorToHSV(backgroundColor, hsv);
                if (hsv[2] >= 0.5)
                    textColor = Color.BLACK;

                TextView textView = view.findViewById(resId[i]);
                textView.setText(name);
                textView.setTextColor(textColor);
                textView.setBackgroundColor(backgroundColor);
            }

            return view;
        }
    };

    static class DayDialog extends Dialog
    {
        final Day mDay;

        DayDialog(Activity activity, Day day)
        {
            super(activity);
            mDay = day;
        }

        @Override protected void onCreate(Bundle savedInstance)
        {
            super.onCreate(savedInstance);
            setContentView(R.layout.act_month_day_popup);

            TextView toolbar = findViewById(R.id.toolbar_title);
            ArrayList<String> events = new ArrayList<>();

            if (mDay != null)
            {
                Date date = new Date(mDay.mStart);
                SimpleDateFormat format = new SimpleDateFormat("E d MMM y");

                toolbar.setText(format.format(date));
                for(Event event : mDay.mEvents)
                    events.add(event.mTitle);
            }
            /*else
            {
                // placeholder garbage
                toolbar.setText("MON");
                events.add("poo");
                events.add("wab");
            }*/

            ListView listView = findViewById(R.id.listview);
            listView.setAdapter(new EventAdapter(getContext(), R.layout.act_month_day_event, events, getLayoutInflater()));
        }

        static class EventAdapter extends ArrayAdapter<String>
        {
            final LayoutInflater mInflater;
            final @LayoutRes int mResource;

            public EventAdapter(@NonNull Context context, @LayoutRes int resource, @NonNull List<String> objects, LayoutInflater inflater)
            {
                super(context, resource, objects);
                mInflater = inflater;
                mResource = resource;
            }

            @NonNull
            @Override
            public View getView(int position, View view, @NonNull ViewGroup parent)
            {
                String event = getItem(position);

                if (view == null)
                    view = mInflater.inflate(mResource, parent, false);

                TextView textView = view.findViewById(R.id.event);
                textView.setText(event);

                return view;
            }
        }
    }

    DayDialog mDayDialog = null;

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
        numDays = MonthDayAdapter.GetNumDays();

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
            String text = getContext().getResources().getString(R.string.act_all_day);
            android.graphics.Paint paint = timeText.getPaint();
            int widthPixels = Math.round(paint.measureText(text));
            ViewGroup.LayoutParams layoutParams = timeText.getLayoutParams();
            layoutParams.width = (int)(widthPixels);
            timeText.setLayoutParams(layoutParams);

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
