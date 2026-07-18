package com.mappy.calendar.application;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;

import com.mappy.calendar.R;
import com.mappy.calendar.util.Colors;

import java.util.ArrayList;

class CalendarMonthViewDOWAdapter extends ArrayAdapter<String>
{
    final Context mContext;
    final LayoutInflater mInflater;
    final @LayoutRes int mResource;

    public CalendarMonthViewDOWAdapter(@NonNull Context context, @LayoutRes int resource, LayoutInflater inflater, ArrayList<String> days)
    {
        super(context, resource, days);
        mContext = context;
        mInflater = inflater;
        mResource = resource;
    }

    @Override
    public int getCount()
    {
        return 7;
    }

    @NonNull
    @Override
    public View getView(int position, View view, @NonNull ViewGroup parent)
    {
        String name = getItem(position);

        if (view == null)
            view = mInflater.inflate(mResource, parent, false);

        ViewGroup.LayoutParams layoutParams = view.getLayoutParams();
        layoutParams.height = parent.getHeight();
        view.setLayoutParams(layoutParams);

        @DrawableRes int background = Colors.GetDOWDrawable(mContext, position);
        view.setBackgroundResource(background);

        TextView textView = view.findViewById(R.id.dow);
        textView.setText(name);

        return view;
    }
};
