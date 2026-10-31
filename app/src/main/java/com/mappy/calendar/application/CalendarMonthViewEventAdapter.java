package com.mappy.calendar.application;

import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.mappy.calendar.R;
import com.mappy.calendar.data.Day;
import com.mappy.calendar.data.Event;
import com.mappy.calendar.util.FillFrameLayout;

import java.util.List;

class CalendarMonthViewEventAdapter extends ArrayAdapter<Event>
{
    public static final boolean HasAddButton = true;

    final LayoutInflater mInflater;
    final @LayoutRes int mResource;
    final Day mDay;
    final boolean mShowRange;
    final Event mDummyEvent;

    public CalendarMonthViewEventAdapter(@NonNull Context context, @LayoutRes int resource, @NonNull List<Event> objects, LayoutInflater inflater, Day day, boolean showRange)
    {
        super(context, resource, objects);
        mInflater = inflater;
        mResource = resource;
        mDay = day;
        mShowRange = showRange;

        if (HasAddButton)
            mDummyEvent = new Event();
    }

    @Override
    public int getCount()
    {
        return super.getCount() + (HasAddButton ? 1 : 0);
    }

    @Nullable
    @Override
    public Event getItem(int position)
    {
        int parentCount = super.getCount();
        if (HasAddButton && position == parentCount)
            return mDummyEvent;
        else
            return super.getItem(position);
    }

    public boolean isAddButton(int position)
    {
        return HasAddButton && getItem(position) == mDummyEvent;
    }

    @NonNull
    @Override
    public View getView(int position, View view, @NonNull ViewGroup parent)
    {
        Event event = getItem(position);

        if (view == null)
            view = mInflater.inflate(mResource, parent, false);

        boolean isDummy = (event == mDummyEvent);
        view.findViewById(R.id.act_add_text).setVisibility(isDummy ? View.VISIBLE : View.INVISIBLE);
        view.findViewById(R.id.act_event_container).setVisibility(!isDummy ? View.VISIBLE : View.INVISIBLE);

        FillFrameLayout background = view.findViewById(R.id.background);
        if (isDummy)
        {
            // approximation of non-default button color
            background.setBackgroundColor(Color.DKGRAY);
            background.setAlpha(0.5f);

            Day.Fill fill = new Day.Fill();
            Day.SetClipBounds(background, fill);
        }
        else
        {
            TextView timeTextView = view.findViewById(R.id.act_event_time);
            timeTextView.setText(mDay != null ? mDay.DescribeEvent(getContext(), event, mShowRange) : "");
            Day.PadTextViewTime(timeTextView, mShowRange);

            TextView titleTextView = view.findViewById(R.id.act_event_title);
            titleTextView.setText(event.mTitle);

            Day.Fill fill = new Day.Fill();
            mDay.PopulateFill(event, fill);

            background.setBackgroundColor(event.mColor);
            background.setAlpha(Day.FillOpacity);
            Day.SetClipBounds(background, fill);
        }

        return view;
    }
}
