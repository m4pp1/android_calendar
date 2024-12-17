package com.mappy.widgets.weather.widget;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.LocationSettingsRequest;
import com.google.android.gms.location.LocationSettingsResponse;
import com.google.android.gms.location.SettingsClient;
import com.google.android.gms.tasks.OnFailureListener;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.android.gms.tasks.Task;
import com.mappy.widgets.common.FLogger;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

public class WeatherForecast
{
    private static final String TAG = "Weather.Forecast";

    static boolean MountainView = false; // else: home
    static boolean ForceFallback = false;
    static float FallbackLat = MountainView ?  37.423424f : 50.79f;
    static float FallbackLon = MountainView ? -122.083954f : -1.068f;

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

    WeatherForecast(Context context, Callback callback)
    {
        mCallback = callback;
        StartLocationRequest(context);
    }

    @SuppressLint("MissingPermission")
    public void StartLocationRequest(Context context)
    {
        FLogger.Log(TAG, "StartLocationRequest");

        int permissions = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION);
        if (permissions != PackageManager.PERMISSION_GRANTED)
        {
            FLogger.Log(TAG, "Permission fail, blundering on regardless");
        }

        // Process
        // - https://developer.android.com/develop/sensors-and-location/location/retrieve-current
        //   and following page
        // Configuring emulator location:
        // - https://stackoverflow.com/questions/2279647/how-to-emulate-gps-location-in-the-android-emulator
        // TODO: clearly we need some way of indicating failure (eg. toast) but also success (chosen lat/lon)
        LocationRequest locationRequest = LocationRequest.create();
        LocationSettingsRequest.Builder builder = new LocationSettingsRequest.Builder()
            .addLocationRequest(locationRequest);

        SettingsClient client = LocationServices.getSettingsClient(context);
        Task<LocationSettingsResponse> task = client.checkLocationSettings(builder.build());
        task.addOnSuccessListener(new OnSuccessListener<LocationSettingsResponse>()
        {
            @Override
            public void onSuccess(LocationSettingsResponse locationSettingsResponse)
            {
                FusedLocationProviderClient client = LocationServices.getFusedLocationProviderClient(context);
                Task<Location> lastLocation = client.getLastLocation();
                lastLocation.addOnSuccessListener(
                    new OnSuccessListener<Location>()
                    {
                        @Override
                        public void onSuccess(Location location)
                        {
                            float lat = FallbackLat;
                            float lon = FallbackLon;
                            boolean legit = false;

                            if (ForceFallback)
                                ;
                            else if (location != null)
                            {
                                lat = (float)location.getLatitude();
                                lon = (float)location.getLongitude();
                                legit = true;
                            }
                            else
                                FLogger.Log(TAG, "- null location");

                            OnLocation(lat, lon, legit);
                        }
                    });
                lastLocation.addOnFailureListener(
                    new OnFailureListener()
                    {
                        @Override
                        public void onFailure(@NonNull Exception e)
                        {
                            FLogger.Log(TAG, "- getLastLocation failure: " + e);
                            OnLocation(FallbackLat, FallbackLon, false);
                        }
                    });
            }
        });
        task.addOnFailureListener(new OnFailureListener()
        {
            @Override
            public void onFailure(@NonNull Exception e)
            {
                FLogger.Log(TAG, "- checkLocationSettings failure: " + e);
                OnLocation(FallbackLat, FallbackLon, false);
            }
        });
    }

    public void OnLocation(float lat, float lon, boolean legit)
    {
        FLogger.Log(TAG, "OnLocation Lat:" + lat + " Lon:" + lon + " legit:" + legit);
        Thread thread = new Thread(() ->
        {
            long start = System.currentTimeMillis();

            String urlPath = BuildURL(lat, lon);
            String json = DownloadForecast(urlPath);
            Record[] records = BuildRecords(json);

            long time = System.currentTimeMillis() - start;
            FLogger.Log(TAG, "Got forecast in " + Long.toString(time) + "ms");

            mCallback.ForecastComplete(records);
        });
        thread.start();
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
        try
        {
            URL url = new URL(urlPath);
            HttpURLConnection connection = (HttpURLConnection)url.openConnection();
            connection.setConnectTimeout(10 * 1000);
            connection.setReadTimeout(10 * 1000);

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
            FLogger.Log(TAG, "DownloadForecast: " + e);
            return null;
        }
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
}
