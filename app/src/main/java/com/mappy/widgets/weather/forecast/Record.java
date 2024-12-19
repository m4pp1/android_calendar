package com.mappy.widgets.weather.forecast;

import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;

public class Record
{
    private static final String TAG = "Weather.Forecast.Record";

    // strictly we should store a Location here
    public Date mDate;
    public int mPrecipChance;
    public int mTemp;
    public int mWMOCode;

    public boolean Read(JSONObject jsonObject)
    {
        try
        {
            String time = jsonObject.getString("time");

            mDate = GetDateFormat().parse(time);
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
            date.setTime(mDate.getTime());

            String time = GetDateFormat().format(date);

            jsonObject.put("time", time);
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
