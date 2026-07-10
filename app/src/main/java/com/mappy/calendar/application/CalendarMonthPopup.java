package com.mappy.calendar.application;

import android.app.Activity;
import android.app.Dialog;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.graphics.Point;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.view.Display;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;

import com.mappy.calendar.R;
import com.mappy.calendar.util.Day;
import com.mappy.calendar.util.Event;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

class CalendarMonthPopup extends Dialog
{
    final Day mDay;

    CalendarMonthPopup(Activity activity, Day day)
    {
        super(activity);
        mDay = day;
    }

    @Override protected void onCreate(Bundle savedInstance)
    {
        super.onCreate(savedInstance);
        setContentView(R.layout.act_month_day_popup);

        // wider dialogs:
        // failed, but felt right: https://stackoverflow.com/a/67087298
        // - create a style in styles.xml deriving android:style/Theme.Dialog
        //   and set this our LinearLayout as android:theme="@style/DayPopupStyle"
        //   (this much does work, as other themes affect the colouring)
        // - set android:windowMinWidthMajor (or windowFixedWidthMajor) to "90%"
        //   note major means landscape
        //   seems ignored
        // feels hacky, but works: https://stackoverflow.com/a/57396286
        Window window = getWindow();
        Display display = window.getWindowManager().getDefaultDisplay();
        Point size = new Point();
        display.getSize(size);
        window.setLayout( (int)(size.x * 0.80), WindowManager.LayoutParams.WRAP_CONTENT);

        TextView toolbar = findViewById(R.id.toolbar_title);
        ArrayList<Event> events = new ArrayList<>();

        if (mDay != null)
        {
            Date date = new Date(mDay.mStart);
            SimpleDateFormat format = new SimpleDateFormat("E d MMM y");
            toolbar.setText(format.format(date));

            events = mDay.mEvents;
        }

        ListView listView = findViewById(R.id.listview);
        listView.setAdapter(new EventAdapter(getContext(), R.layout.act_month_day_event, events, getLayoutInflater(), mDay));
        listView.setOnItemClickListener(this::EventClicked);
    }

    public void EventClicked(AdapterView<?> parent, View view, int position, long id)
    {
        Event event = mDay.mEvents.get(position);

        // from CalendarActivity.OnEventClicked()
        Uri uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.mID);
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setData(uri);
        getContext().startActivity(intent);
    }

    static class EventAdapter extends ArrayAdapter<Event>
    {
        final LayoutInflater mInflater;
        final @LayoutRes int mResource;
        final Day mDay;

        public EventAdapter(@NonNull Context context, @LayoutRes int resource, @NonNull List<Event> objects, LayoutInflater inflater, Day day)
        {
            super(context, resource, objects);
            mInflater = inflater;
            mResource = resource;
            mDay = day;
        }

        @NonNull
        @Override
        public View getView(int position, View view, @NonNull ViewGroup parent)
        {
            Event event = getItem(position);

            if (view == null)
                view = mInflater.inflate(mResource, parent, false);

            TextView timeTextView = view.findViewById(R.id.act_event_time);
            timeTextView.setText(mDay != null ? mDay.DescribeEvent(getContext(), event) : "");
            Day.PadTextViewTime(timeTextView);

            TextView titleTextView = view.findViewById(R.id.act_event_title);
            titleTextView.setText(event.mTitle);

            return view;
        }
    }
}
