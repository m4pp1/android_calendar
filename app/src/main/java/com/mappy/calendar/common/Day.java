package com.mappy.calendar.common;

import java.sql.Time;

/**
 * Created by mappy on 08/12/2016.
 */

public class Day
{
    public static final int NumRows = 4;

    long mStart;
    long mEnd;
    public String mDOW;
    public int mDOM;
    public String mRows[];
    public Boolean mGotResults = false;

    Day(long start, long end, String dow, int dom)
    {
        mStart = start;
        mEnd = end;
        mDOW = dow;
        mDOM = dom;
        ClearRows();
    }

    void ClearRows()
    {
        mRows = new String[NumRows];
    }
}
