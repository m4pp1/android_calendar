package com.mappy.widgets.weather.widget;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

public class WeatherForecast
{
    private static final String TAG = "WeatherForecast";

    public class Record
    {
        String mTime;
        int mPrecipChance;
        int mTemp;
        int mWMOCode;
    };

    public interface Callback
    {
        void ForecastComplete(Record[] records);
    };
    Callback mCallback;

    enum Stat
    {
        Time,
        TempActual,
        TempFeelsLike,
        RainChance,
        WMOCode,

        Num
    };
    static String StatName[] =
    {
        "time",                      // Time. ISO8601
        "temperature_2m",            // TempActual
        "apparent_temperature",      // TempFeelsLike
        "precipitation_probability", // RainChance (0..100)
        "weather_code",              // WMOCode. See bottom of https://open-meteo.com/en/docs
    };

    WeatherForecast(Callback callback)
    {
        mCallback = callback;

        Thread thread = new Thread(() ->
        {
            long start = System.currentTimeMillis();

            String urlPath = BuildURL();
            String json = DownloadForecast(urlPath);
            Record[] records = BuildRecords(json);

            long time = System.currentTimeMillis() - start;
            Log.d(TAG, "Got forecast in " + Long.toString(time) + "ms");

            mCallback.ForecastComplete(records);
        });
        thread.start();
    }

    String BuildURL()
    {
        float latitude  = 50.79f;
        float longitude = -1.068f;
        int numDays = 2; // need an extra day to straddle midnight

        String urlPath = "https://api.open-meteo.com/v1/forecast";
        urlPath += "?latitude=" + Float.toString(latitude);
        urlPath += "&longitude=" + Float.toString(longitude);
        urlPath += "&forecast_days=" + Integer.toString(numDays);
        for(int statIndex = 0; statIndex < Stat.Num.ordinal(); ++statIndex)
            if (statIndex != 0) // time is returned regardless
            {
                urlPath += "&hourly="; // it accepts a comma-separated list, but it's simpler to format if we repeat hourly=
                urlPath += StatName[statIndex];
            }

        return urlPath;
    }

    String DownloadForecast(String urlPath)
    {
        try
        {
            URL url = new URL(urlPath);
            HttpURLConnection connection = (HttpURLConnection)url.openConnection();

            InputStream inputStream = connection.getInputStream();
            InputStreamReader inputStreamReader = new InputStreamReader(inputStream, "utf-8");
            BufferedReader bufferedReader = new BufferedReader(inputStreamReader);

            StringBuilder builder = new StringBuilder();
            String line;
            while( (line = bufferedReader.readLine()) != null)
                builder.append(line + "\n");

            inputStream.close();

            return builder.toString();
        }
        catch(Exception e)
        {
            Log.d(TAG, "oof: " + e);
            return null;
        }
    }

    Record[] BuildRecords(String jsonString)
    {
        try
        {
            JSONObject root = new JSONObject(jsonString);
            JSONObject hourly = root.getJSONObject("hourly");
            if (hourly != null)
            {
                JSONArray[] stats = new JSONArray[Stat.Num.ordinal()];
                boolean ok = false;
                int numRecords = 0;
                for(int statIndex = 0; statIndex < Stat.Num.ordinal(); ++statIndex)
                {
                    String statName = StatName[statIndex];
                    JSONArray array = hourly.getJSONArray(statName);

                    if (statIndex == 0)
                    {
                        ok = true;
                        numRecords = array.length();
                    }
                    else if (array.length() != numRecords)
                        ok = false;

                    stats[statIndex] = array;
                }

                if (ok)
                {
                    JSONArray time = stats[Stat.Time.ordinal()];
                    JSONArray temp = stats[Stat.TempActual.ordinal()];
                    JSONArray rain = stats[Stat.RainChance.ordinal()];
                    JSONArray code = stats[Stat.WMOCode.ordinal()];

                    Record[] records = new Record[numRecords];
                    for(int recordIndex = 0; recordIndex < numRecords; ++recordIndex)
                    {
                        Record record = new Record();

                        record.mTime =         time.getString(recordIndex);
                        record.mTemp =         (int)temp.getDouble(recordIndex);
                        record.mPrecipChance = rain.getInt(recordIndex);
                        record.mWMOCode =      code.getInt(recordIndex);

                        records[recordIndex] = record;
                    }

                    return records;
                }
            }
        }
        catch(/*JSON*/Exception e)
        {
            Log.d(TAG, "oof: " + e);
        }

        return null;
    }
}
