package com.mappy.widgets.calendar.util;

import java.sql.Time;

/**
 * Created by mappy on 08/12/2016.
 */

public class Day
{
    public static final int NumRows = 4;

    public long mStart;
    public long mEnd;
    public String mDOWString;
    public int mDOW;
    public int mDOM;
    public DayEvent[] mRows;
    public Boolean mGotResults = false;

    Day(long start, long end, String dowString, int dow, int dom)
    {
        mStart = start;
        mEnd = end;
        mDOWString = dowString;
        mDOW = dow;
        mDOM = dom;
        ClearRows();
    }

    void ClearRows()
    {
        mRows = new DayEvent[NumRows];
    }
}
