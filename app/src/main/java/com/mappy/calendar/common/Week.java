package com.mappy.calendar.common;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;

import android.content.Context;

/**
 * Created by mappy on 08/12/2016.
 */

public class Week
    implements Query.ResultsHandler
{
    private static final String TAG = Week.class.getName();

    //
    // public interface
    //

    public interface Handler
    {
        public void Process(Day[] days);
    }

    public static final int NumDays = 7;

    public static Calendar GetTodayStart()
    {
        Calendar startTime = Calendar.getInstance();
        startTime.setTime(new Date());
        startTime.set(Calendar.HOUR_OF_DAY, 0);
        startTime.set(Calendar.MINUTE, 0);
        startTime.set(Calendar.SECOND, 0);
        startTime.set(Calendar.MILLISECOND, 0);
        //startTime.add(Calendar.DAY_OF_YEAR, 2); // debug
        return startTime;
    }

    public Week(Context context, Calendar start, Handler handler)
    {
        mHandler = handler;

        Calendar end = (Calendar) start.clone();
        end.add(Calendar.DATE, 1);
        //end.add(Calendar.MILLISECOND, -1);

        for(int dayIndex = 0; dayIndex < NumDays; ++dayIndex)
        {
            SimpleDateFormat dayFormat = new SimpleDateFormat("E");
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

            Day day = new Day(
                start.getTimeInMillis(),
                end.getTimeInMillis(),
                dayFormat.format(start.getTime()),
                dow,
                start.get(Calendar.DAY_OF_MONTH));
            mDays[dayIndex] = day;

            new Query(context,
                day.mStart,
                day.mEnd,
                this,
                dayIndex);

            start.add(Calendar.DATE, 1);
            end.add(Calendar.DATE, 1);
        }
    }

    public void ProcessResults(Results results, int resultsParam)
    {
        // set mDayResults[dayIndex]
        int dayIndex = resultsParam;
        assert(dayIndex < NumDays);

        assert(mDayResults[dayIndex] == null);
        mDayResults[dayIndex] = results;

        // received all data?
        boolean done = true;
        for(Results iterResult : mDayResults)
            if (iterResult == null)
                done = false;

        // pass data back to handler
        if (done)
        {
            FillRows();
            mHandler.Process(mDays);
        }
    }

    //
    // private interface
    //

    private Day mDays[] = new Day[NumDays];
    private Handler mHandler;
    private Results mDayResults[] = new Results[NumDays];

    private void FillRows()
    {
        // build hashmap
        class UnscopedEvent
        {
            int firstDay, lastDay;
            String title;
        };
        HashMap<Long, UnscopedEvent> unscopedEventHashMap = new HashMap<>();

        for(int dayIndex = 0; dayIndex < NumDays; ++dayIndex)
        {
            Results results = mDayResults[dayIndex];
            for(Results.Event event : results.events)
            {
                if (!unscopedEventHashMap.containsKey(event.id))
                {
                    UnscopedEvent unscopedEvent = new UnscopedEvent();
                    unscopedEvent.firstDay = dayIndex;
                    unscopedEvent.lastDay = dayIndex;
                    unscopedEvent.title = event.title;
                    unscopedEventHashMap.put(event.id, unscopedEvent);
                }
                else
                {
                    UnscopedEvent unscopedEvent =unscopedEventHashMap.get(event.id);
                    unscopedEvent.firstDay = Math.min(unscopedEvent.firstDay, dayIndex);
                    unscopedEvent.lastDay = Math.max(unscopedEvent.lastDay, dayIndex);
                }
            }
        }

        // iterate hashmap, populating mDays[].mRows[]
        // since this is a hashmap, the iteration order is a little odd
        for(HashMap.Entry<Long, UnscopedEvent> entry : unscopedEventHashMap.entrySet())
        {
            UnscopedEvent unscopedEvent = entry.getValue();
            int firstDay = unscopedEvent.firstDay;
            int lastDay = unscopedEvent.lastDay;

            int rowIndex = FindRowForEvent(firstDay, lastDay);

            if (rowIndex != -1)
                SetRowData(firstDay, lastDay, rowIndex, unscopedEvent.title);
        }
    }

    private int FindRowForEvent(int firstDay, int lastDay)
    {
        for(int row = 0; row < Day.NumRows; ++row)
        {
            Boolean ok = true;

            for(int day = firstDay; day <= lastDay; ++day)
            {
                if (mDays[day].mRows[row] != null)
                    ok = false;
            }

            if (ok)
                return row;
        }

        return -1;
    }

    private void SetRowData(int firstDay, int lastDay, int row, String description)
    {
        for(int day = firstDay; day <= lastDay; ++day)
        {
            mDays[day].mRows[row] = description;
        }
    }
}
