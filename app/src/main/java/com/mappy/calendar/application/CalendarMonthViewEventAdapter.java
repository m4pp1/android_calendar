package com.mappy.calendar.application;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;

import com.mappy.calendar.R;
import com.mappy.calendar.util.Day;
import com.mappy.calendar.util.Event;

import java.util.List;

class CalendarMonthViewEventAdapter extends ArrayAdapter<Event>
{
    final LayoutInflater mInflater;
    final @LayoutRes int mResource;
    final Day mDay;
    final boolean mShowRange;

    public CalendarMonthViewEventAdapter(@NonNull Context context, @LayoutRes int resource, @NonNull List<Event> objects, LayoutInflater inflater, Day day, boolean showRange)
    {
        super(context, resource, objects);
        mInflater = inflater;
        mResource = resource;
        mDay = day;
        mShowRange = showRange;
    }

    @NonNull
    @Override
    public View getView(int position, View view, @NonNull ViewGroup parent)
    {
        Event event = getItem(position);

        if (view == null)
            view = mInflater.inflate(mResource, parent, false);

        TextView timeTextView = view.findViewById(R.id.act_event_time);
        timeTextView.setText(mDay != null ? mDay.DescribeEvent(getContext(), event, mShowRange) : "");
        Day.PadTextViewTime(timeTextView, mShowRange);

        TextView titleTextView = view.findViewById(R.id.act_event_title);
        titleTextView.setText(event.mTitle);

        View background = view.findViewById(R.id.background);
        background.post(() ->
            {
                Day.Fill fill = new Day.Fill();
                mDay.PopulateFill(event, fill);

                background.setBackgroundColor(event.mColor);
                background.setAlpha(Day.FillOpacity);
                Day.SetClipBounds(background, fill);
            });

        return view;
    }
}
