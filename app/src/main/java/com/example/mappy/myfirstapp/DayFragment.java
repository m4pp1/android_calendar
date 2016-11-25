package com.example.mappy.myfirstapp;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.provider.CalendarContract;
import android.os.Bundle;
import android.support.v4.app.ListFragment;
import android.support.v4.app.LoaderManager;
import android.support.v4.content.CursorLoader;
import android.support.v4.content.Loader;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.SimpleCursorAdapter;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;

public class DayFragment extends ListFragment
    implements LoaderManager.LoaderCallbacks<Cursor>
{
    private static final String TAG = DayFragment.class.getName();

    String[] EVENT_PROJECTION = new String[] {
        //CalendarContract.Events.CALENDAR_ID,
        CalendarContract.Events._ID,
        CalendarContract.Events.TITLE,
    };

    /*ArrayList<String> items = new ArrayList<>();
    ArrayAdapter<String> mAdapter;*/
    SimpleCursorAdapter mAdapter;

    Calendar mStartOfDay;
    Calendar mEndOfDay;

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

        // set some member vars to use in onCreateLoader
        // probably these could go in the Bundle?
        mStartOfDay = startOfDay;
        mEndOfDay = endOfDay;

        // Setup our adapter
        String[] fromColumns = { CalendarContract.Events.TITLE };
        int[] toViews = { R.id.event };

        mAdapter = new SimpleCursorAdapter(
            getActivity(),
            R.layout.day_fragment_event, // our custom row layout
            null, // null cursor
            fromColumns,
            toViews,
            0); // see FLAG_REGISTER_CONTENT_OBSERVER in https://developer.android.com/reference/android/widget/CursorAdapter.html
        setListAdapter(mAdapter);
        getLoaderManager().initLoader(0, null, this);

/*
        //mAdapter = new ArrayAdapter<String>(getActivity(), android.R.layout.simple_list_item_1, items);
        mAdapter = new ArrayAdapter<String>(
                getActivity(),
                R.layout.day_fragment_event,//android.R.layout.simple_list_item_1,
                items);
        setListAdapter(mAdapter);
        items.add("bum" + mStartOfDay);
*/
    }

    public Loader<Cursor> onCreateLoader(int id, Bundle args)
    {
        // or, CONTENT_BY_DAY_URI example here https://github.com/CyanogenMod/android_packages_apps_Calendar/blob/cm-12.0/src/com/android/calendar/Event.java#L307
        // find events which start before the end of today (ie. discard events which start after today)
        // and those which end before the start of today (ie. discard events which end before today)
        String selection = "(" +
                "(" + CalendarContract.Events.DTSTART + " <= " + mEndOfDay.getTimeInMillis() + ") AND " +
                "(" + CalendarContract.Events.DTEND   + " >= " + mStartOfDay.getTimeInMillis() + ") AND " +
                "(" + CalendarContract.Events.VISIBLE + " == " + "1))";

        return new CursorLoader(
                getActivity(),
                CalendarContract.Events.CONTENT_URI,
                EVENT_PROJECTION,
                selection,
                null,
                null);
    }

    public void onLoadFinished(Loader<Cursor> loader, Cursor data)
    {
        mAdapter.swapCursor(data);
/*
        ListView listField = (ListView) getListView();
        int count = listField.getAdapter().getCount();
        if (count != 0)
        {
            Object item = listField.getAdapter().getItem(0);
            item = item;
        }
        count = count;*/
/*
        Log.d(TAG, "Events for " + mStartOfDay);

        while (data.moveToNext())
        {
            // Get the field values
            long calID = data.getLong(0);
            String title = data.getString(1);

            // Do something with the values...
            Log.d(TAG, title);

        }
*/
    }

    public void onLoaderReset(Loader<Cursor> loader)
    {
        mAdapter.swapCursor(null);
    }
}
