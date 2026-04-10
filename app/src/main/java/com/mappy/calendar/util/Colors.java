package com.mappy.calendar.util;

import android.content.Context;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;

import com.mappy.calendar.R;
import com.mappy.calendar.common.Preferences;

public class Colors {
    public static @ColorRes int GetDOWColor(Context context, int index)
    {
        if (Preferences.GetColorsMode(context) == 0)
            return mDOWColors[index];
        else
            return R.color.colorDowX;
    }

    public static @DrawableRes int GetDOWDrawable(Context context, int index)
    {
        if (Preferences.GetColorsMode(context) == 0)
            return mDOWDrawables[index];
        else
            return R.drawable.day_border_top_dowx;
    }

    static @ColorRes int[] mDOWColors =
    {
        R.color.colorDow0,
        R.color.colorDow1,
        R.color.colorDow2,
        R.color.colorDow3,
        R.color.colorDow4,
        R.color.colorDow5,
        R.color.colorDow6,
    };

    static @DrawableRes int[] mDOWDrawables =
    {
        R.drawable.day_border_top_dow0,
        R.drawable.day_border_top_dow1,
        R.drawable.day_border_top_dow2,
        R.drawable.day_border_top_dow3,
        R.drawable.day_border_top_dow4,
        R.drawable.day_border_top_dow5,
        R.drawable.day_border_top_dow6,
    };
}
