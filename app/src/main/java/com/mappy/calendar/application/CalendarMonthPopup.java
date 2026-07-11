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
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;

import com.mappy.calendar.R;
import com.mappy.calendar.util.Colors;
import com.mappy.calendar.util.Day;
import com.mappy.calendar.util.Event;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

class CalendarMonthPopup extends Dialog
{
    Day mDay;
    ListView mListView;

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

        // dim the background further, better for dark mode
        // as we're using a black background where you'd normally use elevation
        //window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        //window.getAttributes().dimAmount = 0.8f;

        TextView toolbar = findViewById(R.id.toolbar_title);

        if (mDay != null)
        {
            Date date = new Date(mDay.mStart);
            SimpleDateFormat format = new SimpleDateFormat("E d MMM y");
            toolbar.setText(format.format(date));

            @DrawableRes int dowDrawable = Colors.GetDOWDrawable(getContext(), mDay.mDOW);
            toolbar.setBackgroundResource(dowDrawable);
        }

        mListView = findViewById(R.id.listview);
        mListView.setOnItemClickListener(this::EventClicked);
        CreateListViewAdapterForDay();

        Button addButton = findViewById(R.id.add_button);
        addButton.setOnClickListener(this::AddClicked);
    }

    void CreateListViewAdapterForDay()
    {
        ArrayList<Event> events = new ArrayList<>();

        if (mDay != null)
            events = mDay.mEvents;

        mListView.setAdapter(new EventAdapter(getContext(), R.layout.act_month_day_event, events, getLayoutInflater(), mDay));
    }

    public void Refresh(ArrayList<Day> newDays)
    {
        for(Day newDay : newDays)
        {
            if (newDay.mStart == mDay.mStart)
            {
                mDay = newDay;
                CreateListViewAdapterForDay();
            }
        }
    }

    void EventClicked(AdapterView<?> parent, View view, int position, long id)
    {
        Event event = mDay.mEvents.get(position);

        // from CalendarActivity.OnEventClicked()
        Uri uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.mID);
        Intent intent = new Intent(Intent.ACTION_VIEW)
            .setData(uri);
        getContext().startActivity(intent);
    }

    void AddClicked(View v)
    {
        // https://developer.android.com/guide/components/intents-common#AddEvent
        // - back bug
        //   - issue
        //     - https://stackoverflow.com/questions/13081767/how-to-return-back-to-my-application-after-calling-external-intent-calendar-ap
        //       this doesn't return focus to our app, instead to google calendar (so you have to press back again)
        //     - if we save Activity passed to ctor we can call startActivityForResult,
        //       but the callback to that still comes after the second back
        //   - suggested solution seems to be
        //     - registerForActivityResult, which is only available from a ComponentActivity
        //     - or provide the ui to create the event yourself
        //   - right now i'm not up for either ;P
        // - lagged refresh (see CalendarActivity.onActivityResult comment)
        //   - i've plumbed everything through so that we get notifications when our activity
        //     (finally) gets OnCalendarChanged
        //   - but possibly we can try again at restoring the manual refresh in there.
        //     obviously this means we need to use startActivityForResult()
        //     (and check for added vs cancelled)
        //     then deal with plumbing the result back through
        Intent intent = new Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, mDay.mStart);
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
            boolean showRange = true;
            timeTextView.setText(mDay != null ? mDay.DescribeEvent(getContext(), event, showRange) : "");
            Day.PadTextViewTime(timeTextView, showRange);

            TextView titleTextView = view.findViewById(R.id.act_event_title);
            titleTextView.setText(event.mTitle);

            return view;
        }
    }
}
