package com.mappy.widgets.calendar.util;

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
        long    id;
        String  title;
        int     color;
    };

    ArrayList<Event> events = new ArrayList<Event>();
}
