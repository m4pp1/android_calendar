package com.mappy.calendar.common;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

public class PermissionsRequiringActivity
    extends FragmentActivity
{
    private static final String TAG = "Permissions";

    private static final int RC_READ_CALENDAR = 0;

    public interface Callback
    {
        void OnResult(boolean success);
    }
    private Callback mCallback;

    public void StartRequestingPermissions(Callback callback)
    {
        Log.d(TAG, "CheckPermissions");

        mCallback = callback;
        if (ContextCompat.checkSelfPermission(getApplicationContext(), android.Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED)
        {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.READ_CALENDAR}, RC_READ_CALENDAR);
        }
        else
        {
            mCallback.OnResult(true);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults)
    {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        Log.d(TAG, "onRequestPermissionsResult");

        boolean success = false;
        switch (requestCode)
        {
            case RC_READ_CALENDAR:
            {
                // If request is cancelled, the result arrays are empty.
                if (grantResults.length > 0 && grantResults[0] != PackageManager.PERMISSION_GRANTED)
                    ShowPermissionsFailedMessage();
                else
                    success = true;
            }
        }

        if (mCallback != null)
            mCallback.OnResult(success);
    }

    private void ShowPermissionsFailedMessage()
    {
        Log.d(TAG, "ShowPermissionsMessage");

        // present some kind of 'no permissions' page

        /*
        textPermissions.setVisibility(View.VISIBLE);
        buttonPermissions.setVisibility(View.VISIBLE);

        listView.setVisibility(View.INVISIBLE);
        */
    }
}
