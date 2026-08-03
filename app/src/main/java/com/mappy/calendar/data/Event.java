package com.mappy.calendar.data;

// note that (at time of writing) an Event has a Start end End
// so when an event spans multiple days, each Day has a unique Event
// (previously i called this class DayEvent, but it's not that helpful a distinction)
public class Event
{
    public long    mStart; // see #timezone
    public long    mEnd;   // see #timezone
    public long    mID; // event id
    public long    mCalendarID = -1;
    public String  mTitle;
    public int     mColor;
    public int     mNumDays = 1;
}
