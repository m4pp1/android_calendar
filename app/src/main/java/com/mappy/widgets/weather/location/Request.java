package com.mappy.widgets.weather.location;

import static com.google.android.gms.location.LocationRequest.PRIORITY_BALANCED_POWER_ACCURACY;
import static com.google.android.gms.location.LocationRequest.PRIORITY_LOW_POWER;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.IntentSender;
import android.content.pm.PackageManager;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.google.android.gms.common.api.ResolvableApiException;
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

public class Request
{
    private static final String TAG = "Weather.Location.Request";

    static final boolean MountainView = false; // else: home
    static boolean ForceFallback = false;
    static float FallbackLat = MountainView ?  37.423424f : 50.79f;
    static float FallbackLon = MountainView ? -122.083954f : -1.068f;

    public interface Callback
    {
        void OnLocation(float lat, float lon, String errorOrNull);
    }

    @SuppressLint("MissingPermission")
    public Request(Context context, Callback callback, Activity activity)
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
                Task<android.location.Location> lastLocation = client.getCurrentLocation(PRIORITY_BALANCED_POWER_ACCURACY, null);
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
                                if (location != null)
                                {
                                    lat = (float)location.getLatitude();
                                    lon = (float)location.getLongitude();
                                }
                                else
                                    FLogger.Log(TAG, "- null location");

                                callback.OnLocation(lat, lon, null); // TODO: remove fallback stuff
                            }
                        });
                lastLocation.addOnFailureListener(
                        new OnFailureListener()
                        {
                            @Override
                            public void onFailure(@NonNull Exception e)
                            {
                                FLogger.Log(TAG, "- getLastLocation failure: " + e);

                                if (activity != null)
                                    HandleException(activity, e);

                                callback.OnLocation(FallbackLat, FallbackLon, "GetLastLocation: " + e.getMessage());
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
                if (activity != null)
                    HandleException(activity, e);

                callback.OnLocation(FallbackLat, FallbackLon, "CheckLocation: " + e.getMessage());
            }
        });
    }

    void HandleException(Activity activity, Exception e)
    {
        // handle "6: RESOLUTION_REQUIRED"
        if (e instanceof ResolvableApiException)
        {
            ResolvableApiException rae = (ResolvableApiException)e;
            try
            {
                // this starts another activity
                // it won't attempt to retry, it's up to the caller to issue another Request
                rae.startResolutionForResult(activity, 0);
            }
            catch(IntentSender.SendIntentException e2)
            {
                e2.printStackTrace();
            }
        }
    }
}
