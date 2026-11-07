package com.mappy.calendar.application;

import android.Manifest;
import android.content.ContentUris;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.CalendarContract;
import android.os.Bundle;

import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.ListView;

import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.appcompat.widget.Toolbar;

import java.text.DateFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

import com.mappy.calendar.util.CalendarPreferences;
import com.mappy.loglib.FLogger;
import com.mappy.calendar.R;
import com.mappy.calendar.data.Day;
import com.mappy.calendar.data.Event;
import com.mappy.calendar.data.Query;
import com.mappy.calendar.util.CalendarChangedHook;
import com.mappy.calendar.util.ManualRefresh;
import com.mappy.calendar.common.PermissionsRequiringActivity;
import com.mappy.calendar.common.Resurrector;

public class CalendarActivity
    extends PermissionsRequiringActivity
    implements PermissionsRequiringActivity.Callback, ManualRefresh.Callback, CalendarChangedHook.Callback, CalendarWeekViewEventAdapter.EventClickedHandler
{
    private static final String TAG = "Calendar.Activity";
    private static final int ACTIVITY_RESULT_CLICK_EVENT = 2000;
    private static final int ACTIVITY_RESULT_OPEN_CALENDAR = 3000;
    private static final int ACTIVITY_RESULT_PREFERENCES = 5000;

    enum EPortraitView
    {
        WeekView,
        MonthView,
    }
    EPortraitView GetPortraitView()
    {
        int action = CalendarPreferences.GetWidgetClickAction(this);
        switch(CalendarPreferences.WidgetClickAction.values()[action])
        {
            case ApplicationMonthView:
                return EPortraitView.MonthView;
            case ApplicationWeekView:
            default:
                return EPortraitView.WeekView;
        }
    }

    private static final String[] readCalendarPermissions = { Manifest.permission.READ_CALENDAR };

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
    final int NumEventRows = 3; // TODO: config?

    int mMonthOffset = 0;
    CalendarMonthViewDayAdapter.ViewData mMonthViewData = null;
    CalendarMonthViewDayAdapter mMonthViewDayAdapter = null;
    Button mOpenButton = null;
    boolean mLandscape;

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfiguration)
    {
        super.onConfigurationChanged(newConfiguration);

        SetOrientation(newConfiguration.orientation);
    }

    void SetOrientation(int orientation)
    {
        mMonthViewDayAdapter = null;
        mEventListView = null;
        mOpenButton = null;

        @LayoutRes int dayResource = R.layout.act_month_listitem_day;
        boolean createMonthView = false;
        mLandscape = (orientation == Configuration.ORIENTATION_LANDSCAPE);
        if (mLandscape)
        {
            setContentView(R.layout.act_month);
            createMonthView = true;
        }
        else
        {
            Toolbar toolbar;
            if (GetPortraitView() == EPortraitView.WeekView)
            {
                setContentView(R.layout.act_week);
                toolbar = findViewById(R.id.act_week_toolbar);
            }
            else
            {
                setContentView(R.layout.act_portrait_month);
                toolbar = findViewById(R.id.act_week_toolbar);
                createMonthView = true;
                dayResource = R.layout.act_month_listitem_day_portrait;
            }

            mOpenButton = findViewById(R.id.act_week_launch);

            // toolbar
            setSupportActionBar(toolbar);
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        CalculateMonthViewData();

        if (createMonthView)
        {
            String[] shortWeekdays = new DateFormatSymbols().getShortWeekdays();
            ArrayList<String> dayNames = new ArrayList<>();
            int dowOffset = WeekLocale.GetDOWOffset();
            for (int i = 0; i < 7; ++i)
                dayNames.add(shortWeekdays[((i + dowOffset) % 7) + WeekLocale.androidFirstDayOfWeek].toUpperCase());

            GridView dows = findViewById(R.id.month_dow);
            dows.setAdapter(new CalendarMonthViewDOWAdapter(this, R.layout.act_month_listitem_dow, getLayoutInflater(), dayNames));

            GridView days = findViewById(R.id.month_days);
            days.setAdapter(mMonthViewDayAdapter = new CalendarMonthViewDayAdapter(this, dayResource, getLayoutInflater(), days));

            if (mLandscape)
                days.setOnItemClickListener(this::OpenPopup);
            else
            {
                mEventListView = findViewById(R.id.events_listview);

                ViewGroup eventsContainer = findViewById(R.id.events_container);
                ViewGroup.LayoutParams params = eventsContainer.getLayoutParams();
                params.height = (int)(getResources().getDimension(R.dimen.month_day_event_height) * NumEventRows);
                params.height += mEventListView.getDividerHeight() * (NumEventRows - 1);
                params.height += eventsContainer.getPaddingTop() + eventsContainer.getPaddingBottom();
                eventsContainer.setLayoutParams(params);

                days.setOnItemClickListener((parent, view, position, id) -> PortraitShowEventsForDay(position));
                days.setChoiceMode(AbsListView.CHOICE_MODE_SINGLE);
                days.setSelector(R.drawable.month_day_selector);
                // android studio warning
                // - for android studio warning, see https://stackoverflow.com/a/50345118
                // alt implementation
                // - implementing a custom control would let us roll hover-selection into
                //   normal 'selection', which would be pretty nice
                // - however don't have a plan for landscape mode (probably a hover popup)
                //   and don't want to add more code to handle the variation now
                // - generally thinking about talkback is quite an interesting task
                // - this warning remains as a reminder ;P
                // selector bugs
                // - generally what i have copes well with the gridview losing focus
                //   and keeping the 'selector' visible, but the drag operation we handle
                //   here doesn't. consequently, if you drag, then focus another control
                //   (eg. the events list) we do lose the selector.
                //   i tried replacing this with performItemClick() - but then the selector
                //   position isn't updated. calling setSelector() again, or .getSelector()
                //   then invalidateDrawable() on it doesn't help
                // - note that month_day_selector doesn't have *any* conditions, just a single
                //   drawable, which implies it isn't condition checks failing.
                //   https://developer.android.com/guide/topics/resources/color-list-resource
                //   says checks are traversed in order and the first match uses its drawable
                days.setOnTouchListener(new View.OnTouchListener()
                {
                    @Override
                    public boolean onTouch(View v, MotionEvent event)
                    {
                        if (event.getAction() == MotionEvent.ACTION_MOVE)
                        {
                            int oldPosition = days.getCheckedItemPosition();
                            int newPosition = days.pointToPosition((int)event.getX(),(int)event.getY());
                            if (newPosition != -1 && newPosition != oldPosition)
                            {
                                // even longer version of the requestFocusFromTouch() code we needed below
                                days.clearFocus();
                                days.setItemChecked(oldPosition, false);

                                days.requestFocusFromTouch();
                                days.setSelection(newPosition);
                                days.setItemChecked(newPosition, true);
                                days.requestFocus();

                                PortraitShowEventsForDay(newPosition);
                            }
                        }

                        //Log.d(TAG, "touch event: " + event.toString());
                        return false;
                    }
                });

                Button scrollButton;
                scrollButton = findViewById(R.id.act_month_prev);
                scrollButton.setOnClickListener(v -> ScrollMonth(-1));
                scrollButton = findViewById(R.id.act_month_next);
                scrollButton.setOnClickListener(v -> ScrollMonth(+1));

                // now ui basics are established, try to restore cache
                if (mMonthViewCachedData != null)
                {
                    mMonthViewDayAdapter.setDays(mMonthViewCachedData.mActivityDays, mMonthViewData);
                    SelectDayForMS(mMonthViewCachedData.mSelectedDayMS);
                    RestoreState();
                }
            }
        }

        // install click handler
        if (mOpenButton != null)
            mOpenButton.setOnClickListener(this::LaunchCalendar);
    }

    boolean ShouldRenameOpenButton()
    {
        return mOpenButton != null && GetPortraitView() == EPortraitView.MonthView;
    }

    static class WeekLocale
    {
        // afaics we can localise (lol) our us/uk issues here
        // - month view is the only place where days aren't shown relative to the current day
        //   so this is the main place we have to deal with 'start day' problems
        // - technically StartWeekQuery() also maps from Calendar.DAY_OF_WEEK to the 'dow' index,
        //   written to Day.mDOW, which is then used in Colors.java lookups.
        //   for a pretty rainbow you'd want the first day which appears here to be red,
        //   but surely mondays are always red because garfield ;P
        static int androidFirstDayOfWeek = 1; // Calendar.DAY_OF_WEEK is insane: 0=invalid, Calendar.SUNDAY=1, Calendar.MONDAY=2
        static int GetDOWOffset()
        {
            // dowOffset = 1 for UK (week starts monday), 0 for US (week starts sunday)
            return Calendar.getInstance().getFirstDayOfWeek() - androidFirstDayOfWeek;
        }
    }

    void CalculateMonthViewData()
    {
        Calendar startDate = Query.GetTodayStart();
        startDate.add(Calendar.MONTH, mMonthOffset);

        mMonthViewData = new CalendarMonthViewDayAdapter.ViewData();
        mMonthViewData.mFirstDayOfSelectedMonth = (Calendar)startDate.clone();

        SimpleDateFormat monthFormat = new SimpleDateFormat("MMMM yyyy");
        String monthName = monthFormat.format(startDate.getTime());

        int todayMonth = startDate.get(Calendar.MONTH);
        startDate.set(Calendar.DAY_OF_WEEK, WeekLocale.androidFirstDayOfWeek + WeekLocale.GetDOWOffset());
        while (startDate.get(Calendar.DAY_OF_MONTH) > 1 && todayMonth == startDate.get(Calendar.MONTH))
            startDate.add(Calendar.DAY_OF_MONTH, -7);
        mMonthViewData.mFirstDayOnCalendar = (Calendar)startDate.clone();

        if (ShouldRenameOpenButton())
            mOpenButton.setText(monthName);
    }

    void ScrollMonth(int offset)
    {
        mMonthOffset += offset;
        CalculateMonthViewData();

        // long-route to LetsGo()
        StartRequestingPermissions(readCalendarPermissions, this);
    }

    CalendarMonthViewPopup mDayPopup = null;

    void OpenPopup(AdapterView<?> parent, View view, int position, long id)
    {
        CloseDayPopup();
        Day day = mMonthViewDayAdapter.getDayForPosition(position);
        mDayPopup = new CalendarMonthViewPopup(this, day);
        mDayPopup.setOnDismissListener(this::OnPopupDismissed);
        mDayPopup.show();
    }

    void CloseDayPopup()
    {
        if (mDayPopup != null)
        {
            mDayPopup.dismiss();
            mDayPopup = null;
        }
    }

    void OnPopupDismissed(DialogInterface dialog)
    {
        // note: we get an error when we dismiss by clicking outside the dialog,
        // per https://stackoverflow.com/a/45307835
        // implication is this can't be fixed
        mDayPopup = null;
    }
    // << month view

    ListView mEventListView;
    void PortraitShowEventsForDay(int position)
    {
        Day day = mMonthViewDayAdapter.getDayForPosition(position);
        PortraitShowEventsForDay(day);
    }

    void PortraitShowEventsForDay(Day day)
    {
        List<Event> events = (day != null) ? day.mEvents : null;
        boolean hasEvents = !events.isEmpty() || CalendarMonthViewEventAdapter.HasAddButton;
        if (hasEvents)
        {
            CalendarMonthViewEventAdapter adapter = new CalendarMonthViewEventAdapter(this, R.layout.act_month_day_event, events, getLayoutInflater(), day, CalendarMonthViewPopup.showRange);
            mEventListView.setAdapter(adapter);
            mEventListView.setOnItemClickListener(
                (parent, view, position1, id) ->
                {
                    if (position1 >= 0 && position1 < events.size())
                    {
                        Event event = events.get(position1);
                        OnEventClicked(event);
                    }
                    else if (adapter.isAddButton(position1))
                        OnAddEventClicked(day.mStart);
                    else
                        Log.e(TAG, "mEventListView.onItemClick invalid index");
                }
            );

            boolean needScroll = (adapter.getCount() > NumEventRows);
            mEventListView.setVerticalScrollBarEnabled(needScroll);
        }

        DrawCurrentTimeIndicator(day.mStart);

        mMonthViewCachedData.mSelectedDayMS = (day != null) ? day.mStart : -1;
    }

    void DrawCurrentTimeIndicator(long ms)
    {
        LinearLayout gapL = findViewById(R.id.gap_l);
        LinearLayout fill = findViewById(R.id.fill);
        LinearLayout gapR = findViewById(R.id.gap_r);

        // guards, since this is called on a timer
        if (gapL == null || fill == null || gapR == null)
            return;

        Calendar startOfDay = Query.GetTodayStart();
        if (startOfDay.getTimeInMillis() == ms)
        {
            long startOfDayMS = startOfDay.getTimeInMillis();

            Calendar endOfDay = (Calendar)startOfDay.clone();
            endOfDay.add(Calendar.DATE, 1);
            long endOfDayMS = endOfDay.getTimeInMillis();

            long dayLengthMS = endOfDayMS - startOfDayMS;

            Calendar now = Calendar.getInstance();
            long nowMS = now.getTimeInMillis();
            nowMS -= startOfDayMS;

            float dayNormal = (float)nowMS / (float)dayLengthMS;

            LinearLayout.LayoutParams params;

            params = (LinearLayout.LayoutParams)gapL.getLayoutParams();
            params.weight = dayNormal;
            gapL.setLayoutParams(params);

            params = (LinearLayout.LayoutParams)gapR.getLayoutParams();
            params.weight = 1.0f - dayNormal;
            gapR.setLayoutParams(params);

            fill.setVisibility(View.VISIBLE);
        }
        else
            fill.setVisibility(View.GONE);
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

    // periodic timer to repaint current time indicator
    final long OneMinute = 60 * 1000;
    final long RefreshInterval = 30 * OneMinute;
    final Handler mHandler = new Handler(Looper.getMainLooper());
    final Runnable mRefreshRunnable = new Runnable()
    {
        @Override
        public void run()
        {
            if (mMonthViewCachedData != null)
                DrawCurrentTimeIndicator(mMonthViewCachedData.mSelectedDayMS);

            TimerStart();
        }
    };

    void TimerStart()
    {
        mHandler.postDelayed(mRefreshRunnable, RefreshInterval);
    }

    void TimerStop()
    {
        mHandler.removeCallbacks(mRefreshRunnable);
    }

    //
    boolean mResumeNeedsRefresh = false;
    boolean mPaused = false;
    EPortraitView mPrePausePortraitView;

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
        TimerStop();
        mPaused = true;
        mPrePausePortraitView = GetPortraitView();
    }

    @Override
    public void onResume()
    {
        super.onResume();
        mPaused = false;

        ForceRefresh();
        TimerStart();
    }

    void ForceRefresh()
    {
        SetActivityBrightness();

        if (GetPortraitView() != mPrePausePortraitView || mResumeNeedsRefresh)
            SetOrientation(getResources().getConfiguration().orientation);

        if (mResumeNeedsRefresh)
        {
            mResumeNeedsRefresh = false;

            StartRequestingPermissions(readCalendarPermissions, this);
        }
    }

    void SetActivityBrightness()
    {
        WindowManager.LayoutParams params = getWindow().getAttributes();
        //Log.d(TAG, "current brightness: " + params.screenBrightness);
        if (CalendarPreferences.GetActivityBrightnessEnable(this))
        {
            // known issue i can't figure out a fix for
            // - if system brightness is above the value we've set, then this will darken the screen :(
            // attempts
            // - there isn't a good way i can find of getting the current brightness to
            //   threshold against this
            // - if we read params.screenBrightness it will be -1, indicating no override
            // - Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS)
            //   returns a value 0..255 but neither range or curve seem to be reliably defined
            //   for all devices, see here and reply at bottom
            //   https://tunjid.medium.com/reverse-engineering-android-pies-logarithmic-brightness-curve-ecd41739d7a2
            // - thread here suggests you can getFloat(), but this gets the same value
            //   https://stackoverflow.com/questions/33063718/getting-the-current-screen-brightness
            // - SCREEN_BRIGHTNESS_FLOAT exists in my api docs, but doesn't resolve in my current setup
            //   and also doesn't work from adb shell for me: "settings get system screen_brightness_float"
            //   returns "null"
            params.screenBrightness = CalendarPreferences.GetActivityBrightnessValue(this);
        }
        else
            params.screenBrightness = -1.0f; // no override
        getWindow().setAttributes(params);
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

        // set mode icon to be opposite of current mode
        MenuItem item = menu.findItem(R.id.action_change_mode);
        item.setIcon((GetPortraitView() == EPortraitView.WeekView) ?
            android.R.drawable.ic_menu_month :
            android.R.drawable.ic_menu_week);

        return true;
    }

    // overflow menu
    @Override
    public boolean onOptionsItemSelected(MenuItem item)
    {
        if (item.getItemId() == R.id.action_refresh)
        {
            RefreshClicked();
            return true;
        }
        else if (item.getItemId() == R.id.action_preferences)
        {
            Intent intent = new Intent(this, PreferencesActivity.class);
            startActivityForResult(intent,  ACTIVITY_RESULT_PREFERENCES);
            return true;
        }
        else if (item.getItemId() == R.id.action_bright)
        {
            boolean enabled = CalendarPreferences.GetActivityBrightnessEnable(this);
            CalendarPreferences.SetActivityBrightnessEnable(this, !enabled);

            SetActivityBrightness();
        }
        else if (item.getItemId() == R.id.action_change_mode)
        {
            // if we've selected this, then we must be in portrait, so cycle between the portrait options
            int widgetClickAction = CalendarPreferences.GetWidgetClickAction(this);
            if (widgetClickAction == CalendarPreferences.WidgetClickAction.ApplicationMonthView.ordinal())
                CalendarPreferences.SetWidgetClickAction(this, CalendarPreferences.WidgetClickAction.ApplicationWeekView.ordinal());
            else
                CalendarPreferences.SetWidgetClickAction(this, CalendarPreferences.WidgetClickAction.ApplicationMonthView.ordinal());

            mResumeNeedsRefresh = true;
            ForceRefresh();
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
        else
        {
            // fallback: during debugging i've requested multiple permissions and not got identical array results
            Log.d(TAG, "callback for unexpected permissions: " + Arrays.toString(permissions));
        }
    }

    // >> refresh
    private void RefreshClicked()
    {
        CancelAnyRefresh();

        new ManualRefresh(this, this, null);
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

    ManualRefresh mRefresh = null;
    // <<

    ArrayList<Query> mPendingQueries = new ArrayList<>();

    private void LetsGo()
    {
        FLogger.Log(TAG, "LetsGo");

        List<String> disabledCalendars = CalendarPreferences.GetDisabledCalendars(this);

        Calendar start;
        int numDays;
        boolean monthView = false;
        if (mLandscape || GetPortraitView() == EPortraitView.MonthView)
        {
            start = (Calendar)mMonthViewData.mFirstDayOnCalendar.clone();
            numDays = CalendarMonthViewDayAdapter.GetNumDays();
            monthView = true;
        }
        else
        {
            start = Query.GetTodayStart();
            numDays = Query.DefaultNumDays;
        }

        // create week (and start its query)
        mPendingQueries.clear();
        mPendingQueries.add(new Query(getApplicationContext(), "ACT", start, numDays, disabledCalendars, this::ProcessMonth));

        // conditionally create second query for
        if (monthView && mMonthViewCachedData != null)
        {
            Calendar end = (Calendar)start.clone();
            end.add(Calendar.DATE, numDays);

            if (mMonthViewCachedData.mSelectedDayMS < start.getTimeInMillis() ||
                    mMonthViewCachedData.mSelectedDayMS >= end.getTimeInMillis())
            {
                Log.d(TAG, "need second query for selected day");

                Calendar selectedDayStart = (Calendar)start.clone();
                selectedDayStart.setTimeInMillis(mMonthViewCachedData.mSelectedDayMS);
                mPendingQueries.add(new Query(getApplicationContext(), "AC2", selectedDayStart, 1, disabledCalendars, this::ProcessSecond));
            }
        }
    }

    void ProcessMonth(Query query, Day[] days, boolean valid)
    {
        // cruft to workaround existing use of static lists
        ArrayList<Day> activityDays = new ArrayList<>(Arrays.asList(days));

        // sort each day's events by start time
        for(Day day : activityDays)
            day.SortEvents();

        if (mLandscape)
        {
            mMonthViewDayAdapter.setDays(activityDays, mMonthViewData);

            if (mDayPopup != null)
                mDayPopup.Refresh(activityDays);
        }
        else
        {
            if (GetPortraitView() == EPortraitView.WeekView)
            {
                // filter to the week
                long weekStartMS = Query.GetTodayStart().getTimeInMillis();
                int weekLength = Query.DefaultNumDays;
                while (activityDays.size() > 0 && activityDays.get(0).mStart < weekStartMS)
                    activityDays.remove(0);
                while (activityDays.size() > weekLength)
                    activityDays.remove(weekLength);

                // set list adapter
                ListView daysList = findViewById(R.id.act_week_days);
                daysList.setAdapter(new CalendarWeekViewDayAdapter(this, R.layout.act_week_day, this, getLayoutInflater(), daysList, activityDays));
            }
            else
            {
                mMonthViewDayAdapter.setDays(activityDays, mMonthViewData);

                if (mMonthViewCachedData == null)
                    mMonthViewCachedData = new MonthViewCachedData();
                mMonthViewCachedData.mActivityDays = activityDays;
            }
        }

        QueryFinished(query);
    }

    void ProcessSecond(Query query, Day[] days, boolean valid)
    {
        for(Day day : days)
            day.SortEvents();

        if (mMonthViewCachedData == null)
            mMonthViewCachedData = new MonthViewCachedData();
        mMonthViewCachedData.mOtherMonthSelectedDay = days[0];
        QueryFinished(query);
    }

    void QueryFinished(Query query)
    {
        // remove from pending queries and abort if more to wait for
        mPendingQueries.remove(query);
        if (!mPendingQueries.isEmpty())
            return;

        // portrait month view specific code
        if (!mLandscape && GetPortraitView() != EPortraitView.WeekView)
        {
            SelectDayForMS(mMonthViewCachedData.mSelectedDayMS);

            RestoreState();
        }

        // force a widget update, for cases where we've manually refreshed in the activity,
        // got results, and we'd like to see that reflected on the widget immediately
        // rather than waiting for the next ACTION_PROVIDER_CHANGED
        Resurrector.ResurrectWidgets(this);
    }

    void SelectDayForMS(long ms)
    {
        int position = mMonthViewDayAdapter.getPositionForMS(ms);
        if (position != -1)
        {
            GridView daysGridView = findViewById(R.id.month_days);

            // visually select it: https://stackoverflow.com/a/14387512
            daysGridView.requestFocusFromTouch();
            daysGridView.setSelection(position);
            daysGridView.requestFocus();

            // since we've had to go through hoops to do the visual selection,
            // triggering a click with daysGridView.performItemClick() and then
            // relying on its onItemClicked() callback seems pointless -
            // just call its payload directly
            PortraitShowEventsForDay(position);
        }
        else if (mMonthViewCachedData != null && mMonthViewCachedData.mOtherMonthSelectedDay != null && mMonthViewCachedData.mOtherMonthSelectedDay.mStart == ms)
        {
            PortraitShowEventsForDay(mMonthViewCachedData.mOtherMonthSelectedDay);
        }
    }

    private void LaunchCalendar(View view)
    {
        Calendar currTime = Calendar.getInstance();
        long startMillis = currTime.getTimeInMillis();
        if (ShouldRenameOpenButton() && mMonthViewData != null)
            startMillis = mMonthViewData.mFirstDayOfSelectedMonth.getTimeInMillis();

        // https://developer.android.com/guide/topics/providers/calendar-provider.html#intent-view
        Uri.Builder builder = CalendarContract.CONTENT_URI.buildUpon();
        builder.appendPath("time");
        ContentUris.appendId(builder, startMillis);

        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setData(builder.build());
        startActivityForResult(intent, ACTIVITY_RESULT_OPEN_CALENDAR);
    }

    // flicker mitigation when returning from clicking on an event
    // - once we get valid data, save it. now, when we have to recreate our ui from scratch,
    //   we have something to populate it with until we get our data in OnResult()
    //   rather than just showing empty views
    // - in theory the flicker should also be visible when returning from opening the calendar
    //   but i'm assuming there is some subtlety to how android handles that, as
    //   on my tablet that opens opening an event is a popup and the calendar is full-screen
    // - there are definitely going to be cases where this is a bad thing to do,
    //   and we should free the cache, but i'm not sure what they are yet
    class MonthViewCachedData
    {
        ArrayList<Day> mActivityDays;
        Day mOtherMonthSelectedDay;
        long mSelectedDayMS = Query.GetTodayStart().getTimeInMillis();
        int mFirstVisiblePosition;
        int mTop;
    };
    MonthViewCachedData mMonthViewCachedData = null;

    void SaveState()
    {
        mMonthViewCachedData.mFirstVisiblePosition = mEventListView.getFirstVisiblePosition();
        mMonthViewCachedData.mTop = (mEventListView.getChildAt(0) == null) ? 0 : mEventListView.getTop();
    }

    void RestoreState()
    {
        mEventListView.setSelectionFromTop(mMonthViewCachedData.mFirstVisiblePosition, mMonthViewCachedData.mTop);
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

        // note that if you edit and save and event, 'back' will take you to google calendar
        // you'll need a second back to return to this activity.
        // - this is a known google calendar issue, see
        //   https://stackoverflow.com/questions/69121198/calendar-intent-returns-back-to-calendar-app-when-save-or-back-is-clicked?rq=3
        // - i think the intention is that you create your own ui for viewing events
        //   and possibly even editing them
        // - for now i'll take this quirk over reimplementing all that myself

        SaveState();
    }

    void OnAddEventClicked(long startMS)
    {
        Log.d(TAG, "add");

        // https://developer.android.com/identity/providers/calendar-provider#intent-view
        // note: seemingly doesn't require Manifest.permission.WRITE_CALENDAR
        Intent intent = new Intent(Intent.ACTION_INSERT)
                .setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMS);
        //intent.putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true); // goes one day back, implying some timezone issue (tested outside BST)

        startActivityForResult(intent, ACTIVITY_RESULT_CLICK_EVENT);

        // - probably see notes in CalendarMonthViewPopup.AddClicked(), where i tried this before,
        //   but tbh lag is the main issue here
        // as per OnEventClicked() we return to google calendar, not our own app

        SaveState();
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
                /* previously disabled this with reasoning:
                   - this simple refresh never really achieved anything
                   - we have to wait for either CalendarChangedHook.Callback
                     or a manually triggered one, which are both covered now
                    ultimately we can hopefully remove this and the enums
                 */
                mResumeNeedsRefresh = true;
                break;
            case ACTIVITY_RESULT_PREFERENCES:
                /* removing for now: if we changed portrait mode, this breaks. use something generic instead
                ListView daysList = findViewById(R.id.act_week_days);
                CalendarWeekViewDayAdapter adapter = (CalendarWeekViewDayAdapter) daysList.getAdapter();
                adapter.notifyDataSetChanged();*/ mResumeNeedsRefresh = true;
                break;
        }
    }
}
