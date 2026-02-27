package com.mappy.widgets.calendar.util;

import java.util.ArrayList;

/**
 * Created by mappy on 08/12/2016.
 */

public class Day
{
    public static final int NumRows = 4;

    // set during creation
    public long mStart;
    public long mEnd;
    public String mDOWString;
    public int mDOW;
    public int mDOM;

    // set as as Querys complete
    public ArrayList<Event> mEvents = null;

    // set once we have a full Week
    public Event[] mRows;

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
        mRows = new Event[NumRows];
    }
}
