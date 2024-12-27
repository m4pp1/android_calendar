package com.mappy.widgets.weather.forecast;

import static android.content.Context.POWER_SERVICE;

import android.content.Context;
import android.os.AsyncTask;
import android.os.PowerManager;

import com.mappy.widgets.common.FLogger;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;

public class Query extends AsyncTask<Void, Void, Record[]>
{
    private static final String TAG = "Weather.Forecast.Query";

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
        RainMM,
        RainChance,
        WindSpeed,
        WMOCode,

        Num
    };
    static String[] StatName =
    {
        "time",                      // Time. ISO8601
        "temperature_2m",            // TempActual
        "apparent_temperature",      // TempFeelsLike
        "rain",                      // RainMM
        "precipitation_probability", // RainChance (0..100)
        "wind_speed_10m",            // WindSpeed
        "weather_code",              // WMOCode. See bottom of https://open-meteo.com/en/docs
    };

    public Query(Context context, Callback callback, float lat, float lon, boolean legit)
    {
        mContext = context;
        mCallback = callback;
        mLon = lon;
        mLat = lat;
        mLegit = legit;
    }

    Context  mContext;
    float mLat, mLon;
    boolean  mLegit;

    @Override
    protected Record[] doInBackground(Void... voids)
    {
        long start = System.currentTimeMillis();

        String urlPath = BuildURL(mLat, mLon);
        String json = DownloadForecast(urlPath);
        Record[] records = BuildRecords(json);

        long time = System.currentTimeMillis() - start;
        FLogger.Log(TAG, "Got forecast in " + Long.toString(time) + "ms");

        return records;
    }

    @Override
    public void onPostExecute(Record[] records)
    {
        mCallback.ForecastComplete(records);
    }

    String BuildURL(float latitude, float longitude)
    {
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
        String result = null;

        // just wrap a wakelock around the download, potentially we can wrap the whole process
        // but this seems to break quite easily (ConnectException, SocketTimeoutException) without wakelocks
        // TODO: potentially we could make this optional, but i hope it should be quick, esp with other timeouts
        PowerManager powerManager = (PowerManager)mContext.getSystemService(POWER_SERVICE);
        PowerManager.WakeLock wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,
                "Forecast::Wakelock");
        wakeLock.acquire(30 * 1000);

        FLogger.Log(TAG, "Taking wakelock");

        try
        {
            FLogger.Log(TAG, "new URL");

            URL url = new URL(urlPath);

            FLogger.Log(TAG, "openConnection");
            HttpURLConnection connection = (HttpURLConnection)url.openConnection();
            connection.setConnectTimeout(15 * 1000);
            connection.setReadTimeout(15 * 1000);

            FLogger.Log(TAG, "create readers");
            InputStream inputStream = connection.getInputStream();
            InputStreamReader inputStreamReader = new InputStreamReader(inputStream, StandardCharsets.UTF_8);
            BufferedReader bufferedReader = new BufferedReader(inputStreamReader);

            // we'll generally get a context switch during the reader setup above
            // if all is well, we'll come back here later,
            // otherwise we'll get an exception and possibly get task killed.
            // this doesn't seem avoidable, so just behave as nicely as we can
            FLogger.Log(TAG, "read");
            StringBuilder builder = new StringBuilder();
            String line;
            while( (line = bufferedReader.readLine()) != null)
                builder.append(line + "\n");

            FLogger.Log(TAG, "close");
            inputStream.close();

            FLogger.Log(TAG, "toString");
            result = builder.toString();
        }
        catch(Exception e)
        {
            FLogger.Log(TAG, "DownloadForecast: " + e);
        }

        FLogger.Log(TAG, "release");
        wakeLock.release();

        return result;
    }

    Record[] BuildRecords(String jsonString)
    {
        try
        {
            if (jsonString == null)
            {
                // happens if DownloadForecast() fails
                // simpler to catch this early
                // afaics root and hourly are non-null in this case, and array becomes null
                FLogger.Log(TAG, "BuildRecords: null string");
                return null;
            }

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

                    if (array == null)
                    {
                        FLogger.Log(TAG, "BuildRecords: empty array at " + statIndex);
                    }
                    else if (statIndex == 0)
                    {
                        ok = true;
                        numRecords = array.length();
                    }
                    else if (array.length() != numRecords)
                    {
                        FLogger.Log(TAG, "BuildRecords: array length discrepancy at " + statIndex);
                        ok = false;
                    }

                    stats[statIndex] = array;
                }

                if (ok)
                {
                    JSONArray time          = stats[Stat.Time.ordinal()];
                    JSONArray temp          = stats[Stat.TempActual.ordinal()];
                    JSONArray tempFeelsLike = stats[Stat.TempFeelsLike.ordinal()];
                    JSONArray rainChance    = stats[Stat.RainChance.ordinal()];
                    JSONArray rainMM        = stats[Stat.RainMM.ordinal()];
                    JSONArray windSpeed     = stats[Stat.WindSpeed.ordinal()];
                    JSONArray code          = stats[Stat.WMOCode.ordinal()];

                    Record[] records = new Record[numRecords];
                    for(int recordIndex = 0; recordIndex < numRecords; ++recordIndex)
                    {
                        Record record = new Record();
                        String timeString = time.getString(recordIndex);

                        record.mDate         = TimeStringToDate(timeString);
                        record.mTempActual   = temp.getDouble(recordIndex);
                        record.mTempFeelsLike= tempFeelsLike.getDouble(recordIndex);
                        record.mRainChance   = rainChance.getInt(recordIndex);
                        record.mRainMM       = rainMM.getDouble(recordIndex);
                        record.mWindSpeed    = windSpeed.getDouble(recordIndex);
                        record.mWMOCode      = code.getInt(recordIndex);

                        records[recordIndex] = record;
                    }

                    return records;
                }
                else
                    FLogger.Log(TAG, "BuildRecords: !ok");
            }
            else
                FLogger.Log(TAG, "BuildRecords: no hourly data");
        }
        catch(/*JSON*/Exception e)
        {
            FLogger.Log(TAG, "BuildRecords: " + e);
        }

        return null;
    }

    Date TimeStringToDate(String time)
    {
        String isoTime = time;
        isoTime = isoTime.replace('T', ' ');

        Date date = null;

        try
        {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm");
            date = format.parse(isoTime);
        }
        catch(Exception e)
        {
            e.printStackTrace();
        }

        return date;
    }
}
