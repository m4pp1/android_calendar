package com.mappy.widgets.weather.forecast;

import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;

public class Record
{
    private static final String TAG = "Weather.Forecast.Record";

    // strictly we should store a Location here
    public Calendar mTime;
    public String mTimeString;
    public int mPrecipChance;
    public int mTemp;
    public int mWMOCode;

    public boolean Read(JSONObject jsonObject)
    {
        try
        {
            String time = jsonObject.getString("time");
            Date date = GetDateFormat().parse(time);

            Calendar calendar = Calendar.getInstance();
            calendar.setTimeInMillis(date.getTime());

            mTime = calendar;
            mTimeString = jsonObject.getString("timeString");
            mPrecipChance = jsonObject.getInt("precip");
            mTemp = jsonObject.getInt("temp");
            mWMOCode = jsonObject.getInt("wmo");

            return true;
        }
        catch (Exception e)
        {
            Log.d(TAG, "Read: " + e);
        }

        return false;
    }

    public void Write(JSONObject jsonObject)
    {
        try
        {
            Date date = new Date();
            date.setTime(mTime.getTimeInMillis());

            String time = GetDateFormat().format(date);

            jsonObject.put("time", time);
            jsonObject.put("timeString", mTimeString);
            jsonObject.put("precip", mPrecipChance);
            jsonObject.put("temp", mTemp);
            jsonObject.put("wmo", mWMOCode);
        }
        catch (JSONException e)
        {
            Log.d(TAG, "Write: " + e);
        }
    }

    private SimpleDateFormat GetDateFormat()
    {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm");
    }
}
