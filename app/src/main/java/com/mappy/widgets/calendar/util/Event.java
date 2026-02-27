package com.mappy.widgets.calendar.util;

// note that an Event has a Start end End
// so when an event spans multiple days, each Day has a unique Event
// (previously i called this class DayEvent, but it's not that helpful a distinction)
public class Event
{
    public long    mStart;
    public long    mEnd;
    public long    mID;
    public String  mTitle;
    public int     mColor;
    public boolean mAllDay;
}
