package com.mappy.calendar.util;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;

import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.CalendarContract;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.loader.content.CursorLoader;
import androidx.loader.content.Loader;

import com.mappy.loglib.FLogger;

/**
 * Created by mappy on 08/12/2016.
 * - TODO: >7 days is not a week ;)
 */

public class Week
    implements EventQuery.ResultsHandler, Loader.OnLoadCompleteListener<Cursor>
{
    private String _TAG = "Cal.Week";
    private String mLogPrefix;
    private String TAG;
    private void SetTag(String logPrefix) { mLogPrefix = logPrefix; TAG = logPrefix + " " + _TAG; }

    private final boolean UberQuery = true;

    public interface Handler
    {
        void Process(Day[] days, boolean valid);
    }

    public static final int DefaultNumDays = 7;

    // #timezone
    // since Calendar.getInstance() does not specify a timezone (eg. TimeZone.getTimeZone("UTC")),
    // and the entire application uses this method as a basis, it means the entire application runs
    // with local timeZone (zone) and local DaylightSavingTime (dst)
    public static Calendar GetTodayStart()
    {
        Calendar startTime = Calendar.getInstance();
        startTime.setTime(new Date());
        startTime.set(Calendar.HOUR_OF_DAY, 0);
        startTime.set(Calendar.MINUTE, 0);
        startTime.set(Calendar.SECOND, 0);
        startTime.set(Calendar.MILLISECOND, 0);
        //startTime.add(Calendar.DAY_OF_YEAR, 2); // debug

        int zoneOffset = startTime.get(Calendar.ZONE_OFFSET);
        int dstOffset = startTime.get(Calendar.DST_OFFSET);
        long t = startTime.getTimeInMillis();

        return startTime;
    }

    private final Context mContext;
    private final Calendar mStart;
    private final List<String> mDisabledCalendars;
    private final Handler mHandler;
    private final Day[] mDays;
    private final int mNumDays;
    private final boolean mHasPermissions;

    private int mNumCalendars = 0;
    private HashMap<Long, Integer> mCalendarIDToColor = new HashMap<>();
    private boolean mAllValid = true;

    public Week(Context context, String logContext, Calendar start, int numDays, List<String> disabledCalendars, Handler handler)
    {
        SetTag(logContext);
        FLogger.Log(TAG, "ctor");

        mContext = context;
        mStart = start;
        mDisabledCalendars = disabledCalendars;
        mHandler = handler;
        mDays = new Day[numDays];
        mNumDays = numDays;

        int permissions = ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CALENDAR);
        mHasPermissions = (permissions == PackageManager.PERMISSION_GRANTED);

        if (mHasPermissions)
            IterateCalendars();
        else
            StartWeekQuery(); // attempting to read calendars will throw exceptions, skip
    }

    // largely a sanity check
    private void IterateCalendars()
    {
        FLogger.Log(TAG, "iter init");

        String[] EVENT_PROJECTION = new String[]
        {
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.CALENDAR_COLOR,
        };

        CursorLoader cursorLoader = new CursorLoader(
                mContext,
                CalendarContract.CalendarEntity.CONTENT_URI,
                EVENT_PROJECTION,
                null,
                null,
                null);
        cursorLoader.registerListener(0, this);
        cursorLoader.startLoading();
    }

    // Loader.OnLoadCompleteListener<Cursor> callback
    public void onLoadComplete(@NonNull Loader<Cursor> loader, Cursor data)
    {
        FLogger.Log(TAG, "iter done. data " + ((data != null) ? "ok" : "null"));

        mNumCalendars = 0;
        if (data == null)
        {
            // see CreateQuery case of mNumCalendars == 0
            Log.e(TAG, "onLoadComplete received null 'data'");
        }
        else
        {
            while (data.moveToNext())
            {
                long calendarId = data.getLong(0);
                String calendarName = data.getString(1);
                int calendarColor = data.getInt(2);
                mCalendarIDToColor.put(calendarId, calendarColor);

                ++mNumCalendars;
                Log.d(TAG, "Found calendar " + calendarId + ": " + calendarName);
            }
        }

        // see EventQuery.onLoadComplete()
        loader.unregisterListener(this);
        loader.cancelLoad();
        loader.stopLoading();
        loader.reset();

        StartWeekQuery();
    }

    static class QueueDay
    {
        QueueDay(Calendar start, Calendar end, int dayIndex)
        {
            mStart = (Calendar)start.clone();
            mEnd = (Calendar)end.clone();
            mDayIndex = dayIndex;
        }
        Calendar mStart;
        Calendar mEnd;
        int mDayIndex;
    }

    void StartWeekQuery()
    {
        FLogger.Log(TAG, "resu init");

        // #timezone: see comment in GetTodayStart()
        // note: Calendar.add() takes care of spanning daylight savings time
        // - if a day needs to be short or longer it will account for that
        //   (and you'll see the delta between the two times being different)
        // - we'll see the Calendar.DST_OFFSET value change on the Calendar
        // - identical .add() logic appears inside the loop and also functions correctly
        // also DST and ZONE are entirely separate
        // - start.get(Calendar.DST_OFFSET) will change during summer time
        // - start.get(Calendar.ZONE_OFFSET) will not
        //   equally start.getTimeZone().getDisplayName() will return "gmt"
        //   throughout summer time: the time zone is not changing,
        //   only the daylight saving time
        // also note that when you change the date in google calendar
        // it will generally immediately change <time zone + dst> below
        Calendar start = (Calendar)mStart.clone();
        Calendar end = (Calendar)start.clone();
        end.add(Calendar.DATE, 1);
        //end.add(Calendar.MILLISECOND, -1);

        ArrayList<QueueDay> queueDays = new ArrayList<>();

        SimpleDateFormat dayFormat = new SimpleDateFormat("E");

        Calendar uberStart = null, uberEnd = null;
        assert(mNumDays > 0); // assert before we null deref

        for(int dayIndex = 0; dayIndex < mNumDays; ++dayIndex)
        {
            int dow = 0;
            switch(start.get(Calendar.DAY_OF_WEEK))
            {
                case Calendar.MONDAY:    dow = 0; break;
                case Calendar.TUESDAY:   dow = 1; break;
                case Calendar.WEDNESDAY: dow = 2; break;
                case Calendar.THURSDAY:  dow = 3; break;
                case Calendar.FRIDAY:    dow = 4; break;
                case Calendar.SATURDAY:  dow = 5; break;
                case Calendar.SUNDAY:    dow = 6; break;
            }

            // #timezone
            // - comment here previously stated that we were supplying times in UTC,
            //   and that events are returned in utc, this is incorrect: we use local time.
            // - we also calculated a bunch of offsets here, but didn't use them.
            //   that work is performed in EventQuery.LoadEvents(), which we call,
            //   see also EventQuery.onLoadComplete()
            long startMS = start.getTimeInMillis();
            long endMS = end.getTimeInMillis();

            /* >> all of this is unused, but i'm keeping it in case
            //    we want to sanity check the comments in the future again
            long deltaMS = endMS - startMS;
            String startTZ = start.getTimeZone().getDisplayName();
            String endTZ = end.getTimeZone().getDisplayName();
            int startZO = start.get(Calendar.ZONE_OFFSET);
            int endZO   = end.get(Calendar.ZONE_OFFSET);
            int startDO = start.get(Calendar.DST_OFFSET);
            int endDO   = end.get(Calendar.DST_OFFSET);

            Calendar utcStart = (Calendar)start.clone();
            //utcStart.set(Calendar.ZONE_OFFSET, 0);
            //utcStart.set(Calendar.DST_OFFSET, 0);

            Calendar utcEnd = (Calendar)end.clone();
            //utcEnd.set(Calendar.ZONE_OFFSET, 0);
            //utcEnd.set(Calendar.DST_OFFSET, 0);
            // << */

            Day day = new Day(
                start.getTimeInMillis(),
                end.getTimeInMillis(),
                dayFormat.format(start.getTime()),
                dow,
                start.get(Calendar.DAY_OF_MONTH));

            mDays[dayIndex] = day;
            if (UberQuery)
            {
                if (uberStart == null)
                    uberStart = (Calendar)start.clone();
                uberEnd = (Calendar)end.clone();
            }
            else
                queueDays.add(new QueueDay(start, end, dayIndex));

            // see comment by end.add() at the start of the function
            start.add(Calendar.DATE, 1);
            end.add(Calendar.DATE, 1);
        }

        if (UberQuery)
        {
            CreateQuery(uberStart, uberEnd, 0);
        }
        else
        {
            // defer CreateQuery() call until all mDays[] have been populated.
            // if it fails, it calls ProcessQuery() which would deref uninitialized entries
            for (QueueDay queueDay : queueDays)
                CreateQuery(queueDay.mStart, queueDay.mEnd, queueDay.mDayIndex);
        }
    }

    private void CreateQuery(Calendar start, Calendar end, int resultsParam)
    {
        String[] NoPermissionsStrings = { "no", "perms", "config", "the", "widget", "to", "fix" };
        String[] NoCalendarsStrings =   { "no", "cals",  "add",    "some", "with",  "google", "calendar" };

        String[] errors;
        if (!mHasPermissions)
            errors = NoPermissionsStrings;
        else if (mNumCalendars == 0)
            errors = NoCalendarsStrings;
        else
            errors = null;

        if (errors != null)
        {
            EventQuery.Results results = new EventQuery.Results();
            int firstIndex = resultsParam;
            int num = 1;

            if (UberQuery)
            {
                // we will only get a single call, so we need to generate everything
                // note that this path won't need an event for every day.
                // but non-uber-query will generate that anyway, so we handle that in the loop
                firstIndex = 0;
                num = errors.length;
            }

            for(int i = firstIndex; i < firstIndex + num; ++i)
            {
                // if we've got here, likely we're a widget and the permissions haven't
                // been accepted through the main app (where it's much simpler to do so,
                // because it has an activity)
                // create a garbage event so we have something to show
                String error = (i < errors.length) ? errors[i] : "";

                Event event = new Event();
                event.mStart = mDays[i].mStart;
                event.mEnd = mDays[i].mEnd;
                event.mID = resultsParam;
                event.mTitle = error;
                event.mNumDays = 1;
                results.mEvents.add(event);
            }

            // call ProcessResults() directly
            ProcessResults(results, resultsParam, false);
        }
        else
        {
            // calls ProcessResults() when complete
            new EventQuery(mContext, mLogPrefix, start, end, mDisabledCalendars, this, resultsParam);
        }
    }

    // Query.ResultsHandler callback
    public void ProcessResults(EventQuery.Results results, int resultsParam, boolean valid)
    {
        if (EventQuery.VerboseQuery)
            FLogger.Log(TAG, "resu done @ " + resultsParam);

        boolean done;
        if (UberQuery)
        {
            for (Event event : results.mEvents)
                if (event.mColor == 0 && mCalendarIDToColor.containsKey(event.mCalendarID))
                    event.mColor = mCalendarIDToColor.get(event.mCalendarID);

            for(Day day : mDays)
            {
                day.mEvents = new ArrayList<>();

                for (Event event : results.mEvents)
                {
                    if (event.mStart >= day.mEnd || event.mEnd <= day.mStart)
                    {
                        // definitely not for us
                    }
                    else
                    {
                        day.mEvents.add(event);
                    }
                }

                // leave mOutStart/mOutEnd uninitialized as we don't have the information
            }

            done = true;
            mAllValid = valid;
        }
        else
        {
            int dayIndex = resultsParam;
            assert (dayIndex < mNumDays);

            assert (mDays[dayIndex].mEvents == null);
            mDays[dayIndex].mOutStart = results.mStart;
            mDays[dayIndex].mOutEnd = results.mEnd;
            mDays[dayIndex].mEvents = results.mEvents;

            for (Event event : mDays[dayIndex].mEvents)
                if (event != null && event.mColor == 0 && mCalendarIDToColor.containsKey(event.mCalendarID))
                    event.mColor = mCalendarIDToColor.get(event.mCalendarID);

            // any invalid data clears the flag
            if (!valid)
                mAllValid = false;

            // received all data?
            done = true;
            for (Day day : mDays)
                if (day.mEvents == null)
                {
                    done = false;
                    break;
                }
        }

        // pass data back to handler
        if (done)
        {
            FillRows(UberQuery ? results : null);

            FLogger.Log(TAG, "resu all done, firing callback");

            mHandler.Process(mDays, mAllValid);
        }
    }

    //
    // rows population
    //

    private static class DayRange
    {
        public int mFirst;
        public int mLast;

        public DayRange(int first, int last)
        {
            mFirst = first;
            mLast = last;
        }
        public void Add(int index)
        {
            mFirst = Math.min(mFirst, index);
            mLast = Math.max(mLast, index);
        }
    }

    @SuppressWarnings("ConstantConditions")
    private void FillRows(EventQuery.Results uberResults)
    {
        if (UberQuery)
        {
            // there are bugs in the non-uber path due to the way it's forced to iterate:
            // - since it only counts ranges, if our time range is a month and an event occurs twice
            //   that means the event has a range of <first day it occurred on> to <last day>
            //   even though it wasn't on the intervening days
            // - this makes it unlikely to be fitted!
            // - we'd really like to be able to identify instances by something other than
            //   their event id (eg. an instance id, there is no such thing)
            // - we have that by default on uber, so just fix the bug on that path

            // gather long events
            // note 'uber' means we are now iterating *instances* of events (ie. if an event occurs more han once, we'll get unique ones)
            ArrayList<Event> longEvents = new ArrayList<>();
            for(Event instanceEvent : uberResults.mEvents)
                if (instanceEvent.mNumDays > 1)
                    longEvents.add(instanceEvent);

            // sort long events by length (so largest ones get a chance to fit first)
            Collections.sort(longEvents, new Comparator<Event>() {
                @Override
                public int compare(Event lhs, Event rhs)
                {
                    // note: reverse sort
                    return Long.compare(
                            rhs.mNumDays,
                            lhs.mNumDays);
                }
            });

            // sort remaining events by time
            Collections.sort(uberResults.mEvents, new Comparator<Event>() {
                @Override
                public int compare(Event lhs, Event rhs)
                {
                    return Long.compare(
                            lhs.mStart,
                            rhs.mStart);
                }
            });

            // process long events, then short events
            for (int pass = 0; pass < 2; ++pass)
            {
                ArrayList<Event> eventList = (pass == 0) ? longEvents : uberResults.mEvents;

                for(Event event : eventList)
                {
                    // in second pass, we want to skip anything from the first pass
                    if (pass == 1 && longEvents.contains(event))
                        continue;

                    // search for first occurrence (if Day had 'julian day' we could skip this, fiddly to get out)
                    int firstDay = -1;
                    for (int iDay = 0; iDay < mDays.length && firstDay == -1; ++iDay)
                    {
                        Day day = mDays[iDay];
                        for (Event dayEvent : day.mEvents)
                            if (dayEvent == event)
                            {
                                firstDay = iDay;
                                break;
                            }
                    }

                    if (firstDay != -1)
                    {
                        int lastDay = firstDay + event.mNumDays - 1;
                        lastDay = Math.min(lastDay, mDays.length - 1);

                        DayRange dayRange = new DayRange(firstDay, lastDay);
                        int rowIndex = FindFreeRowForEvent(dayRange);
                        if (rowIndex != -1)
                            SetRowData(dayRange, rowIndex, event.mID);
                        else
                            Log.d(TAG, "Couldn't find free row for event " + event.mID);
                    }
                    else
                        Log.d(TAG, "Couldn't find first day of event " + event.mID);
                }
            }
        }
        else
        {
            // build hashmap
            HashMap<Long, DayRange> eventIDToDayRange = new HashMap<>();

            for (int dayIndex = 0; dayIndex < mNumDays; ++dayIndex)
            {
                ArrayList<Event> events = mDays[dayIndex].mEvents;
                for (Event event : events)
                {
                    if (!eventIDToDayRange.containsKey(event.mID))
                    {
                        DayRange range = new DayRange(dayIndex, dayIndex);
                        eventIDToDayRange.put(event.mID, range);
                    }
                    else
                    {
                        DayRange range = eventIDToDayRange.get(event.mID);
                        range.Add(dayIndex);
                    }
                }
            }

            // hashmap was convenient for collecting data, but is unsorted
            // so move it back into something ordered
            ArrayList<Long> orderedKeys = new ArrayList<>(eventIDToDayRange.keySet());
            Collections.sort(orderedKeys, new Comparator<Long>()
            {
                @Override
                public int compare(Long lhs, Long rhs)
                {
                    return Long.compare(
                        eventIDToDayRange.get(lhs).mFirst,
                        eventIDToDayRange.get(rhs).mFirst);
                }
            });

            // iterate hashmap, populating mDays[].mRows[]
            for (Long eventID : orderedKeys)
            {
                DayRange dayRange = eventIDToDayRange.get(eventID);

                int rowIndex = FindFreeRowForEvent(dayRange);
                if (rowIndex != -1)
                    SetRowData(dayRange, rowIndex, eventID);
            }
        }
    }

    private int FindFreeRowForEvent(DayRange range)
    {
        for(int row = 0; row < Day.NumRows; ++row)
            if (IsRowFreeForRange(row, range))
                return row;
        return -1;
    }

    private boolean IsRowFreeForRange(int row, DayRange range)
    {
        for(int day = range.mFirst; day <= range.mLast; ++day)
            if (mDays[day].mRows[row] != null)
                return false;
        return true;
    }

    private void SetRowData(DayRange range, int row, long eventID)
    {
        for(int day = range.mFirst; day <= range.mLast; ++day)
        {
            Event event = null;

            ArrayList<Event> events = mDays[day].mEvents;
            for (Event dayEvent : events)
                if (dayEvent.mID == eventID)
                    event = dayEvent;

            if (event == null)
                Log.d(TAG, "couldn't find event " + eventID + " on day " + day);

            mDays[day].mRows[row] = event;
        }
    }
}
