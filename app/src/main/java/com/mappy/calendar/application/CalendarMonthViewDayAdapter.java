package com.mappy.calendar.application;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.GridView;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.annotation.IdRes;
import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;

import com.mappy.calendar.R;
import com.mappy.calendar.util.CalendarPreferences;
import com.mappy.calendar.util.Day;
import com.mappy.calendar.util.Event;
import com.mappy.calendar.util.Week;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;

// TODO: this is really an ArrayAdapter<Day>, but we don't have Day[] in ctor
class CalendarMonthViewDayAdapter extends ArrayAdapter<String>
{
    final boolean LogDayEvents = false;

    public static class ViewData
    {
        Calendar mFirstDayOnCalendar; // fka mCalendarStart
        Calendar mFirstDayOfSelectedMonth;
        // maybe move mDays and mToday here
    }

    final LayoutInflater mInflater;
    final @LayoutRes int mResource;
    final GridView mGridView;
    final boolean mRealEventWidth;
    ArrayList<Day> mDays = null;
    Day mToday = null;
    ViewData mViewData = null;

    public CalendarMonthViewDayAdapter(@NonNull Context context, @LayoutRes int resource, LayoutInflater inflater, GridView gridView)
    {
        super(context, resource);
        mInflater = inflater;
        mResource = resource;
        mGridView = gridView;
        mRealEventWidth = CalendarPreferences.GetActivityRealEventWidth(context);
    }

    void setDays(ArrayList<Day> days, ViewData viewData)
    {
        mDays = days;
        mViewData = viewData;

        Calendar startOfDay = Week.GetTodayStart();
        mToday = getDayForMS(startOfDay.getTimeInMillis());

        notifyDataSetInvalidated();
    }

    final static int NumRows = 5;

    public static int GetNumDays()
    {
        return NumRows * 7;
    }

    @Override
    public int getCount()
    {
        return GetNumDays();
    }

    public Day getDayForPosition(int position)
    {
        if (mViewData != null)
        {
            Calendar date = (Calendar) mViewData.mFirstDayOnCalendar.clone();
            date.add(Calendar.DAY_OF_MONTH, position);
            //int domIndex = date.get(Calendar.DAY_OF_MONTH); << no easy way to return this
            long dayMS = date.getTimeInMillis();
            return getDayForMS(dayMS);
        }
        else
            return null;
    }

    int getPositionForMS(long dayMS)
    {
        if (mDays != null)
            for(int i = 0; i < mDays.size(); ++i)
            {
                Day iterDay = mDays.get(i);
                if (iterDay.mStart == dayMS)
                    return i;
            }

        return -1;
    }

    Day getDayForMS(long dayMS)
    {
        int index = getPositionForMS(dayMS);
        if (index != -1)
            return mDays.get(index);

        return null;
    }

    boolean isSameMonth(Day day)
    {
        Calendar calendarDay = (Calendar)mViewData.mFirstDayOnCalendar.clone();
        calendarDay.setTimeInMillis(day.mStart);

        return
            calendarDay.get(Calendar.MONTH) == mViewData.mFirstDayOfSelectedMonth.get(Calendar.MONTH) &&
            calendarDay.get(Calendar.YEAR) == mViewData.mFirstDayOfSelectedMonth.get(Calendar.YEAR);
    }

    @NonNull
    @Override
    public View getView(int position, View view, @NonNull ViewGroup parent)
    {
        //Day day = getItem(position);
        if (view == null)
            view = mInflater.inflate(mResource, parent, false);

        int parentHeight = mGridView.getHeight();
        parentHeight -= (NumRows - 1) * mGridView.getVerticalSpacing();

        ViewGroup.LayoutParams layoutParams = view.getLayoutParams();
        layoutParams.height = parentHeight / NumRows;
        view.setLayoutParams(layoutParams);

        int domIndex = 0;
        boolean isCurrentMonth = false;
        Day day = getDayForPosition( position );
        if (day != null)
        {
            domIndex = day.mDOM;
            isCurrentMonth = isSameMonth(day);
        }

        TextView dom = view.findViewById(R.id.dom);
        boolean isToday = (day != null) && (day == mToday);
        dom.setText((day != null) ? String.valueOf(/*position*/domIndex) : "");
        dom.setBackgroundResource(R.drawable.filled_rounded_thin);
        dom.setTextColor(isToday ? Color.BLACK : (isCurrentMonth ? Color.WHITE : Color.GRAY));
        dom.setBackgroundColor(isToday ? Color.WHITE : 0);

        if (LogDayEvents) Log.d("woo", "dom " + domIndex);

        @IdRes int[] resId = {
                R.id.event1,
                R.id.event2,
                R.id.event3
        };
        for(int i = 0; i < Day.NumRows; ++i)
        {
            String name = "";
            int backgroundColor = 0; // i suspect 0 isn't opaque, which i think is ok
            int textColor = Color.WHITE;

                /*if (position % 3 == 0)
                {
                    text1 = "poo";
                    text2 = "wab";
                    text3 = "yay";
                }*/

            float fillStart = 0.0f;
            float fillEnd = 1.0f;
            if (day != null)
            {
                Event event = day.mRows[i];
                if (event != null)
                {
                    name = event.mTitle;
                    backgroundColor = event.mColor;

                    boolean allDay = day.EventIsAllDay(event);
                    //boolean allDay = (event.mStart <= day.mOutStart && event.mEnd >= day.mOutEnd);
                    //assert(allDay == event.mAllDay);
                    if (mRealEventWidth)
                    {
                        if (!allDay)
                        {
                            long dayStart = day.mStart;
                            long dayEnd = day.mEnd;

                            long eventStart = Math.max(dayStart, event.mStart);
                            long eventEnd = Math.min(dayEnd, event.mEnd);
                            long dayLength = dayEnd - dayStart;

                            fillStart = (float)(eventStart - dayStart) / (float)dayLength;
                            fillEnd = (float)(eventEnd - dayStart) / (float)dayLength;

                            if (LogDayEvents) Log.d("woo", "[" + i + "] " + event.mTitle + ": " + fillStart + " - " + fillEnd);
                        }
                        else
                        {
                            if (LogDayEvents) Log.d("woo", "[" + i + "] " + event.mTitle);
                        }
                    }
                }
            }

            if (i >= resId.length)
                break;

            float[] hsv = new float[3];
            Color.colorToHSV(backgroundColor, hsv);
            if (hsv[2] >= 0.5)
                textColor = Color.BLACK;

            RelativeLayout layout = view.findViewById(resId[i]);
            int w = layout.getWidth();
            int h = layout.getHeight();

            {
                TextView textView = layout.findViewById(R.id.event);
                textView.setText(name);
                textView.setTextColor(Color.WHITE);
                textView.setClipBounds(new Rect(0, 0, w, h));
            }

            {
                TextView textView = layout.findViewById(R.id.eventAlt);
                textView.setText(name);
                textView.setTextColor(textColor);
                textView.setBackgroundColor(backgroundColor);
                if (mRealEventWidth)
                {
                    textView.setClipBounds(new Rect(
                            (int) (fillStart * (float) w), 0,
                            (int) (fillEnd * (float) w), h));
                }
            }
        }

        return view;
    }
};