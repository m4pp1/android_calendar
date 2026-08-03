package com.mappy.calendar.application;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.mappy.calendar.R;
import com.mappy.calendar.data.Day;
import com.mappy.calendar.util.Colors;

import java.util.ArrayList;

class CalendarWeekViewDayAdapter extends ArrayAdapter<Day>
{
    static class ViewHolder
    {
        ViewHolder(View parent)
        {
            mBubble = parent.findViewById(R.id.act_day_bubble);
            mDowText = parent.findViewById(R.id.act_day_dow);
            mDomText = parent.findViewById(R.id.act_day_dom);
            mEventsList = parent.findViewById(R.id.act_day_events);
        }

        public LinearLayout mBubble;
        public TextView     mDowText;
        public TextView     mDomText;
        public ListView     mEventsList;
    }

    public CalendarWeekViewDayAdapter(@NonNull Context context, int resource, CalendarWeekViewEventAdapter.EventClickedHandler eventClickedHandler, LayoutInflater inflater, ListView listView, ArrayList<Day> days)
    {
        super(context, resource, days);
        mEventClickedHandler = eventClickedHandler;
        mLayoutInflater = inflater;
        mDayListView = listView;
    }

    @NonNull
    @Override
    public View getView(int position, View view, @NonNull ViewGroup parent)
    {
        Day day = getItem(position);

        ViewHolder holder;
        if (view == null)
        {
            view = mLayoutInflater.inflate(R.layout.act_week_day, parent, false);

            holder = new ViewHolder(view);
            view.setTag(holder);

            holder.mEventsList.setAdapter(new CalendarWeekViewEventAdapter(
                    getContext(),
                    R.layout.act_week_day_event,
                    mEventClickedHandler, mLayoutInflater,
                    holder.mEventsList, day));
        }
        else
            holder = (ViewHolder)view.getTag();

        @ColorRes int color = Colors.GetDOWColor(getContext(), day.mDOW);
        ColorStateList colorStateList = ContextCompat.getColorStateList(getContext(), color);
        holder.mBubble.setBackgroundTintList(colorStateList);
        CalendarWeekViewEventAdapter eventAdapter = (CalendarWeekViewEventAdapter)holder.mEventsList.getAdapter();
        eventAdapter.SetColorStateList(colorStateList);
        eventAdapter.notifyDataSetChanged();

        holder.mDowText.setText(day.mDOWString);

        String domString = Integer.toString(day.mDOM);
        holder.mDomText.setText(domString);

        // queue for when we have children
        ListView eventsList = holder.mEventsList;
        eventsList.post(new Runnable()
        {
            @Override
            public void run()
            {
                mHolders[position] = holder;

                Resize();
            }
        });

        return view;
    }

    // the fitting algorithm here isn't perfect by any means, but it's acceptable.
    // i'd prefer something like this https://www.youtube.com/watch?v=by9lQvpvMIc&t=1602s
    // but i have a feeling android's constraint layout should do this and i'm missing something
    void Resize()
    {
        // have we visited all items (and they were all visible)
        for(ViewHolder holder : mHolders)
            if (holder == null)
                return;

        // calculate minimum usable dayHeight[]
        int[] dayHeight = new int[MaxHolders];
        int allDaysHeight = 0;
        for(int i = 0; i < MaxHolders; ++i)
        {
            ViewHolder holder = mHolders[i];

            // calculate height of all events for this day
            ListView eventsList = holder.mEventsList;
            int dividerHeight = eventsList.getDividerHeight();
            int totalHeight = 0;
            if (eventsList.getChildCount() > 0)
            {
                // read the height of the first line and multiply, as the first very likely to be valid.
                // subsequent lines may be cropped, so we can't guarantee we can read their height.
                // note i've set android:maxLines=1 on our TextView as otherwise the maths would break
                // when text is wrapped onto other lines
                View child = eventsList.getChildAt(0);
                totalHeight = eventsList.getCount() * child.getHeight();
                totalHeight += (eventsList.getCount() - 1) * dividerHeight;
            }

            // store it
            dayHeight[i] = Math.max(holder.mBubble.getHeight(), totalHeight);

            allDaysHeight += dayHeight[i];
        }
        allDaysHeight += (MaxHolders - 1) * mDayListView.getDividerHeight();

        boolean[] canExpand = new boolean[MaxHolders];
        boolean willExpand = false;
        int boostedHeight = 0;

        // calculate available area (ie. discarding space used by dividers)
        int windowHeight = mDayListView.getHeight();
        windowHeight -= mDayListView.getDividerHeight() * (mDayListView.getChildCount() - 1);

        if (allDaysHeight <= windowHeight)
        {
            // calculate boost threshold
            int minBoostHeight = windowHeight / mDayListView.getChildCount();

            // how many need expanding, how much area is off-limits
            canExpand = new boolean[MaxHolders];

            int numToExpand = 0;
            int unboostableArea = 0;
            for (int i = 0; i < MaxHolders; ++i) {
                canExpand[i] = (dayHeight[i] < minBoostHeight);
                if (canExpand[i])
                    numToExpand++;
                else
                    unboostableArea += dayHeight[i];
            }

            // calculate a size for any items which should be boosted
            willExpand = (numToExpand > 0);

            int totalBoostableArea = windowHeight - unboostableArea;
            if (numToExpand > 0)
                boostedHeight = totalBoostableArea / numToExpand;
        }

        // apply boost
        for(int i = 0; i < MaxHolders; ++i)
        {
            ViewHolder holder = mHolders[i];

            ListView eventsList = holder.mEventsList;
            int totalHeight;
            if (willExpand && canExpand[i])
                totalHeight = boostedHeight;
            else
                totalHeight = dayHeight[i];

            //Log.d(TAG, "count:" + eventsList.getChildCount() + " bubbleHeight:" + cachedDay.mBubble.getHeight() + " -> " + totalHeight);
            ViewGroup.LayoutParams layoutParams = eventsList.getLayoutParams();
            layoutParams.height = totalHeight;
            eventsList.setLayoutParams(layoutParams);
        }
    }

    final LayoutInflater mLayoutInflater;
    final CalendarWeekViewEventAdapter.EventClickedHandler mEventClickedHandler;
    final ListView mDayListView;

    final int MaxHolders = 7;
    ViewHolder[] mHolders = new ViewHolder[MaxHolders];
}
