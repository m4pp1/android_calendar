package com.example.mappy.myfirstapp;

import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;

public class DayFragment extends Fragment
{
    private static final String TAG = DayFragment.class.getName();

    int mDay;
    long mStartOfDay;
    long mEndOfDay;

    private static final int rowIds[] =
    {
        R.id.event1,
        R.id.event2,
        R.id.event3,
        R.id.event4,
    };
    public static final int numRows = rowIds.length;

    private TextView rowTextView[];
    private String[] mRowString = new String[numRows];

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState)
    {
        // Inflate the layout for this fragment
        View view = inflater.inflate(R.layout.day_fragment, container, false);

        if (rowTextView == null)
        {
            rowTextView = new TextView[numRows];

            for(int i = 0; i < numRows; ++i)
            {
                rowTextView[i] = (TextView) view.findViewById(rowIds[i]);
            }
        }

        return view;
    }

    public void Setup(int id, Calendar startOfDay, Calendar endOfDay)
    {
        mDay = id;

        // Set Day Of Week
        //int dow = startOfDay.get(Calendar.DAY_OF_WEEK);
        SimpleDateFormat dayFormat = new SimpleDateFormat("E");
        String dayName = dayFormat.format(startOfDay.getTime());

        TextView dowField = (TextView) getView().findViewById(R.id.dow);
        dowField.setText(dayName);

        // Set Day Of Month
        int dom = startOfDay.get(Calendar.DAY_OF_MONTH);

        TextView domField = (TextView) getView().findViewById(R.id.dom);
        domField.setText(String.format("%d", dom));

        // set some member vars to use in onCreateLoader
        // probably these could go in the Bundle?
        mStartOfDay = startOfDay.getTimeInMillis();
        mEndOfDay = endOfDay.getTimeInMillis();
    }

    public void ClearRows()
    {
        for(int i = 0; i < numRows; ++i)
        {
            rowTextView[i].setText("");
            rowTextView[i].setHint("");

            mRowString[i] = null;
        }
    }

    public Boolean IsRowInUse(int row)
    {
        return (mRowString[row] != null);
    }

    void SetRowUsed(int row, String description)
    {
        mRowString[row] = description;
        rowTextView[row].setText(description);
    }
}
