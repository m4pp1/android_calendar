package com.example.mappy.myfirstapp;

import android.content.ContentResolver;
import android.database.Cursor;
import android.provider.CalendarContract;
import android.support.v4.app.Fragment;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;

public class DayFragment extends Fragment
{
    private static final String TAG = DayFragment.class.getName();

    int numEvents = 4;
    int eventIds[] =
    {
            R.id.event1,
            R.id.event2,
            R.id.event3,
            R.id.event4,
    };

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                                Bundle savedInstanceState)
    {
        // Inflate the layout for this fragment
        return inflater.inflate(R.layout.day_fragment, container, false);
    }

    public void Setup(ContentResolver cr, Calendar startOfDay, Calendar endOfDay)
    {
        // Set Day Of Week
        int dow = startOfDay.get(Calendar.DAY_OF_WEEK);
        SimpleDateFormat dayFormat = new SimpleDateFormat("E");
        String dayName = dayFormat.format(startOfDay.getTime());

        TextView dowField = (TextView) getView().findViewById(R.id.dow);
        dowField.setText(dayName);

        // Set Day Of Month
        int dom = startOfDay.get(Calendar.DAY_OF_MONTH);

        TextView domField = (TextView) getView().findViewById(R.id.dom);
        domField.setText( String.format("%d",dom) );

        // TODO: this should be async
        ArrayList<String> events = GetDayEvents(cr, startOfDay, endOfDay);

        // Set events from array
        int index = 0;
        for(String e : events)
        {
            TextView eventField = GetEventField(index);
            eventField.setText(e);
            ++index;
        }

        // Pad remaining events with blank strings
        while(index < eventIds.length)
        {
            TextView eventField = GetEventField(index);
            eventField.setText("");
            eventField.setHint(""); // clear this out too, it's useful to have it set during design
            index++;
        }
    }

    private TextView GetEventField(int index)
    {
        LinearLayout layout = (LinearLayout)getView().findViewById(eventIds[index]);
        return (TextView) layout.findViewById(R.id.event);
    }

    private ArrayList<String> GetDayEvents(ContentResolver cr, Calendar timeStart, Calendar timeEnd)
    {
        ArrayList<String> events = new ArrayList<>();

        // or, CONTENT_BY_DAY_URI example here https://github.com/CyanogenMod/android_packages_apps_Calendar/blob/cm-12.0/src/com/android/calendar/Event.java#L307
        // find events which start before the end of today (ie. discard events which start after today)
        // and those which end before the start of today (ie. discard events which end before today)
        String selection = "(" +
                "(" + CalendarContract.Events.DTSTART + " <= " + timeEnd.getTimeInMillis() + ") AND " +
                "(" + CalendarContract.Events.DTEND   + " >= " + timeStart.getTimeInMillis() + ") AND " +
                "(" + CalendarContract.Events.VISIBLE + " == " + "1))";

        // Projection array. Creating indices for this array instead of doing
        // dynamic lookups improves performance.
        String[] EVENT_PROJECTION = new String[] {
                CalendarContract.Events.CALENDAR_ID,
                CalendarContract.Events.TITLE,
        };

        // The indices for the projection array above.
        final int PROJECTION_ID_INDEX = 0;
        final int PROJECTION_TITLE_INDEX = 1;

        // Submit the query and get a Cursor object back.
        Cursor cur = cr.query(CalendarContract.Events.CONTENT_URI, EVENT_PROJECTION, selection, null, null);

        // Use the cursor to step through the returned records
        while (cur.moveToNext())
        {
            // Get the field values
            long calID = cur.getLong(PROJECTION_ID_INDEX);
            String title = cur.getString(PROJECTION_TITLE_INDEX);

            // Do something with the values...
            events.add(title);
        }

        cur.close();

        return events;
    }
}
