package com.mappy.calendar.common;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;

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

            Day day = new Day(
                start.getTimeInMillis(),
                end.getTimeInMillis(),
                dayFormat.format(start.getTime()),
                start.get(Calendar.DAY_OF_MONTH));

            start.add(Calendar.DATE, 1);
            end.add(Calendar.DATE, 1);

            mDays[dayIndex] = day;
        }

        mQuery = new Query(
            context,
            mDays[0].mStart,
            mDays[NumDays - 1].mEnd,
            this);
    }

    public void ProcessResults(Results results)
    {
        // always clear out the rows when we get a new set of data
        // as the query might be re-triggered
        for(int day = 0; day < NumDays; ++day)
            mDays[day].ClearRows();

        // populate mDays[].mRows[]
        for(Results.Event event : results.events)
        {
            int firstDay = GetFirstDayForEvent(event.start);
            if (firstDay == -1)
                continue;

            int lastDay = GetLastDayForEvent(firstDay, event.end);

            int row = FindRowForEvent(firstDay, lastDay);
            if (row != -1)
            {
                SetRowData(firstDay, lastDay, row, event.title);
            }
        }

        // pass data back to handler
        mHandler.Process(mDays);
    }

    //
    // private interface
    //

    private Day mDays[] = new Day[NumDays];
    private Query mQuery;
    private Handler mHandler;

    private int GetFirstDayForEvent(long eventStart)
    {
        for(int day = 0; day < NumDays; ++day)
        {
            if (eventStart < mDays[day].mEnd)
                return day;
        }

        //fail("event couldn't be matched to a day");
        return -1;
    }

    private int GetLastDayForEvent(int startDay, long eventEnd)
    {
        for(int day = startDay; day < NumDays; ++day)
        {
            if (eventEnd <= mDays[day].mEnd)
                return day;
        }

        return NumDays - 1;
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
