package com.mappy.calendar.data;

import android.content.Context;
import android.view.ViewGroup;
import android.widget.TextView;

import com.mappy.calendar.R;
import com.mappy.calendar.util.FillFrameLayout;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;

/**
 * Created by mappy on 08/12/2016.
 */

public class Day
{
    public static final int NumRows = 4;

    // set during creation
    // #timezone mStart and mEnd are in local time
    public final long mStart;
    public final long mEnd;
    public final String mDOWString;
    public final int mDOW;
    public final int mDOM;

    public long mOutStart, mOutEnd; // UTC (not local!) times calculated during EventQuery #timezone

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

    public boolean EventIsAllDay(Event event)
    {
        return (event.mStart <= mStart && event.mEnd >= mEnd);
    }

    public void SortEvents()
    {
        Collections.sort(mEvents, (Event a, Event b) ->
            {
            return Long.compare(a.mStart, b.mStart);
            }
        );
    }

    public String DescribeEvent(Context context, Event event, boolean showRange)
    {
        if (EventIsAllDay(event))
            return context.getString(R.string.act_all_day);
        else
        {
            // to debug the below issue you can add 'dd ' to the start of the format string
            SimpleDateFormat format = new SimpleDateFormat("HH:mm");
            long start = event.mStart;

            // if the event starts before the start of our day,
            // since we only show the start time,
            // it's confusing if we show the time it started on that previous day
            // so just show the start of today
            if (start < mStart)
                start = mStart;

            Date date = new Date(start);
            String text = format.format(date);

            if (showRange)
            {
                long end = Math.min( event.mEnd, mEnd );
                text += " - ";
                text += format.format( new Date(end) );
            }

            return text;
        }
    }

    public static String GetTextViewTimeString(Context context, boolean showRange)
    {
        return context.getResources().getString(showRange ? R.string.act_long_range : R.string.act_all_day);
    }

    public static void PadTextViewTime(TextView textView, boolean showRange)
    {
        // clunky mechanism of setting width to theoretical 'worst case'
        String text = GetTextViewTimeString(textView.getContext(), showRange);
        android.graphics.Paint paint = textView.getPaint();
        int widthPixels = Math.round(paint.measureText(text));
        ViewGroup.LayoutParams layoutParams = textView.getLayoutParams();
        layoutParams.width = (int)(widthPixels);
        textView.setLayoutParams(layoutParams);
    }

    public static class Fill
    {
        public float mStart = 0.0f;
        public float mEnd = 1.0f;

        // could move below methods in here
    };

    public void PopulateFill(Event event, Fill fill)
    {
        if (EventIsAllDay(event))
        {
            fill.mStart = 0.0f;
            fill.mEnd = 1.0f;
        }
        else
        {
            long dayStart = mStart;
            long dayEnd = mEnd;

            long eventStart = Math.max(dayStart, event.mStart);
            long eventEnd = Math.min(dayEnd, event.mEnd);
            long dayLength = dayEnd - dayStart;

            fill.mStart = (float) (eventStart - dayStart) / (float) dayLength;
            fill.mEnd = (float) (eventEnd - dayStart) / (float) dayLength;
        }
    }

    public static void SetClipBounds(FillFrameLayout layout, Fill fill)
    {
        layout.SetFill(fill.mStart, fill.mEnd);
        layout.invalidate();
    }

    public static float FillOpacity = 0.6f;
}
