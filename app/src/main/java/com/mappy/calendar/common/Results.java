package com.mappy.calendar.common;

import java.util.ArrayList;

/**
 * Created by mappy on 08/12/2016.
 */

class Results
{
    static class Event
    {
        long    start;
        long    end;
        String  title;
    };

    ArrayList<Event> events = new ArrayList<Event>();
}
