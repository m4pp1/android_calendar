package com.mappy.widgets.weather.widget;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;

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

public class Location
{
    private static final String TAG = "Weather.Location";

    static final boolean MountainView = false; // else: home
    static boolean ForceFallback = false;
    static float FallbackLat = MountainView ?  37.423424f : 50.79f;
    static float FallbackLon = MountainView ? -122.083954f : -1.068f;

    interface Callback
    {
        void OnLocation(float lat, float lon, boolean legit);
    }

    @SuppressLint("MissingPermission")
    public Location(Context context, Callback callback)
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
                Task<android.location.Location> lastLocation = client.getLastLocation();
                lastLocation.addOnSuccessListener(
                        new OnSuccessListener<android.location.Location>()
                        {
                            @Override
                            public void onSuccess(android.location.Location location)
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

                                callback.OnLocation(lat, lon, legit);
                            }
                        });
                lastLocation.addOnFailureListener(
                        new OnFailureListener()
                        {
                            @Override
                            public void onFailure(@NonNull Exception e)
                            {
                                FLogger.Log(TAG, "- getLastLocation failure: " + e);
                                callback.OnLocation(FallbackLat, FallbackLon, false);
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
                callback.OnLocation(FallbackLat, FallbackLon, false);
            }
        });
    }
}
