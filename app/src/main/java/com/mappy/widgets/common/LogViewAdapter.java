package com.mappy.widgets.common;

import android.content.Context;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.IdRes;
import androidx.annotation.LayoutRes;

import com.mappy.widgets.R;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;

public class LogViewAdapter extends ArrayAdapter<String>
{
    Context mContext;
    ArrayList<String> mStrings;
    LayoutInflater mInflater;
    int mDateSpaces;

    public class Line
    {
        public Line(String line)
        {
            String[] allWords = line.split(" ");
            String[] shortTimeWords = Arrays.copyOfRange(allWords, 3, mDateSpaces - 2);
            String[] timeWords = Arrays.copyOfRange(allWords, 0, mDateSpaces);
            String[] textWords = Arrays.copyOfRange(allWords, mDateSpaces, allWords.length);

            mShortTime = String.join(" ", shortTimeWords);
            mTime = String.join(" ", timeWords);
            mText = String.join(" ", textWords);
        }

        public String mTime;
        public String mShortTime;
        public String mText;
    };

    public LogViewAdapter(
        Context applicationContext,
        @LayoutRes int resource,
        @IdRes int textViewResourceId,
        ArrayList<String> strings)
    {
        super(applicationContext, resource, textViewResourceId, strings);

        mContext = applicationContext;
        mStrings = strings;
        mInflater = LayoutInflater.from(applicationContext);

        String nowText = Calendar.getInstance().getTime().toString();
        mDateSpaces = nowText.split(" ").length;
    }

    @Override
    public View getView(int position, View view, ViewGroup parent)
    {
        view = mInflater.inflate(R.layout.log_entry, null);

        String text = getItem(position);
        Line line = new Line(text);

        TextView timeTextView = view.findViewById(R.id.log_time);
        TextView textTextView = view.findViewById(R.id.log_text);
        timeTextView.setText(line.mShortTime);
        textTextView.setText(line.mText);

        return view;
    }

    public void onItemClick(View view, int position, long id)
    {
        String text = getItem(position);
        Line line = new Line(text);

        Toast.makeText(mContext, line.mTime, Toast.LENGTH_SHORT).show();
    }
}
