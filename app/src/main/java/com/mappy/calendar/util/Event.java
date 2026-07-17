package com.mappy.calendar.util;

// note that (at time of writing) an Event has a Start end End
// so when an event spans multiple days, each Day has a unique Event
// (previously i called this class DayEvent, but it's not that helpful a distinction)
public class Event
{
    public long    mStart; // see #timezone
    public long    mEnd;   // see #timezone
    public long    mID;
    public String  mTitle;
    public int     mColor;
    public int     mNumDays;
    public boolean mAllDay;
}
