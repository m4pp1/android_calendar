package com.mappy.calendar.application;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.mappy.calendar.R;
import com.mappy.calendar.util.Day;
import com.mappy.calendar.util.Event;

class CalendarWeekViewEventAdapter extends ArrayAdapter<Event> implements AdapterView.OnItemClickListener
{
    public interface EventClickedHandler
    {
        void OnEventClicked(Event event);
    }

    public CalendarWeekViewEventAdapter(@NonNull Context context, int resource, EventClickedHandler eventClickedHandler, LayoutInflater inflater, ListView listView, Day day)
    {
        super(context, resource, day.mEvents);

        mEventClickedHandler = eventClickedHandler;
        mLayoutInflater = inflater;

        mDay = day;
        listView.setOnItemClickListener(this);
    }

    void SetColorStateList(ColorStateList colorStateList)
    {
        mColorStateList = colorStateList;
    }

    @NonNull
    @Override
    public View getView(int position, View view, @NonNull ViewGroup parent)
    {
        View eventView = mLayoutInflater.inflate(R.layout.act_week_day_event, parent, false);
        Event event = getItem(position);

        LinearLayout container = eventView.findViewById(R.id.act_event_container);
        container.setBackgroundTintList(mColorStateList);

        TextView timeText = eventView.findViewById(R.id.act_event_time);
        boolean showRange = false;
        timeText.setText(mDay.DescribeEvent(mLayoutInflater.getContext(), event, showRange));
        Day.PadTextViewTime(timeText, showRange);

        TextView rowText = eventView.findViewById(R.id.act_event_title);
        rowText.setHint("");
        rowText.setText(event.mTitle);

        return eventView;
    }

    @Override
    public void onItemClick(AdapterView<?> adapterView, View view, int position, long id)
    {
        Event event = getItem(position);
        mEventClickedHandler.OnEventClicked(event);
    }

    final LayoutInflater mLayoutInflater;
    final EventClickedHandler mEventClickedHandler;
    final Day mDay;
    ColorStateList mColorStateList;
}

