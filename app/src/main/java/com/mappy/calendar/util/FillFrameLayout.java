package com.mappy.calendar.util;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.widget.FrameLayout;

import androidx.annotation.AttrRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StyleRes;

// - need to be able to set the cliprect during layout (eg. Adapter.getView()),
//   but as we want values relative to the total size that implies we need to call getWidth()
//   which isn't available at that point
// - or could use <control>.post() and set it a frame later, but this causes flicker
// - so instead set the fill values in temporaries and set the cliprect on draw
public class FillFrameLayout extends FrameLayout
{
    public FillFrameLayout(@NonNull Context context)
    {
        super(context);
    }

    public FillFrameLayout(@NonNull Context context, @Nullable AttributeSet attrs)
    {
        super(context, attrs);
    }

    public FillFrameLayout(@NonNull Context context, @Nullable AttributeSet attrs, @AttrRes int defStyleAttr)
    {
        super(context, attrs, defStyleAttr);
    }

    public FillFrameLayout(@NonNull Context context, @Nullable AttributeSet attrs, @AttrRes int defStyleAttr, @StyleRes int defStyleRes)
    {
        super(context, attrs, defStyleAttr, defStyleRes);
    }

    public float mFillStart = 0;
    public float mFillEnd = 1.0f;

    public void SetFill(float fillStart, float fillEnd)
    {
        mFillStart = fillStart;
        mFillEnd = fillEnd;
    }

    @Override
    public void draw(Canvas canvas)
    {
        int w = getWidth();
        int h = getHeight();
        setClipBounds(
            new Rect(
                (int) (mFillStart * (float) w), 0,
                (int) (mFillEnd   * (float) w), h));

        super.draw(canvas);
    }
}
