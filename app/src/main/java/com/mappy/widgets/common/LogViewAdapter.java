package com.mappy.widgets.common;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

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

        String line = getItem(position);

        String[] allWords = line.split(" ");
        String[] timeWords = Arrays.copyOfRange(allWords, /*TODO:de-fudge*/1, mDateSpaces /*TODO:de-fudge*/- 2);
        String[] textWords = Arrays.copyOfRange(allWords, mDateSpaces, allWords.length);

        String time = String.join(" ", timeWords);
        String text = String.join(" ", textWords);

        TextView timeTextView = view.findViewById(R.id.log_time);
        TextView textTextView = view.findViewById(R.id.log_text);
        timeTextView.setText(time);
        textTextView.setText(text);

        return view;
    }
}
