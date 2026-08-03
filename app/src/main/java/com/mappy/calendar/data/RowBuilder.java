package com.mappy.calendar.data;

import android.util.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;

// build Day.mRows[] from Day.mEvents[]
class RowBuilder
{
    final String TAG;
    final Day[] mDays;
    int mNumDays;

    RowBuilder(String tag, Day[] days, int numDays)
    {
        TAG = tag;
        mDays = days;
        mNumDays = numDays;
    }

    @SuppressWarnings("ConstantConditions")
    void FillRows(boolean uberQuery, RawQuery.Results uberResults)
    {
        if (uberQuery)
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
}
