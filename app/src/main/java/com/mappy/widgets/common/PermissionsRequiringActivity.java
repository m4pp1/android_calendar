package com.mappy.widgets.common;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import java.util.ArrayList;
import java.util.List;

public class PermissionsRequiringActivity
    extends AppCompatActivity
{
    private static final String TAG = "Common.Permissions";
    private static final int RC_ALL = 0;
    private static final int ACTIVITY_RESULT_SETTINGS = 1000;
    private static final boolean Retry = true;

    public interface Callback
    {
        void OnResult(String[] permissions, boolean success);
    }
    private Callback mCallback;

    // Manifest.permission.READ_CALENDAR
    public void StartRequestingPermissions(String[] permissions, Callback callback)
    {
        Log.d(TAG, "StartRequestingPermissions");

        mCallback = callback;

        List<String> missingPermissions = new ArrayList<String>();
        for(String permission : permissions)
        {
            int ret = ContextCompat.checkSelfPermission(getApplicationContext(), permission);
            if (ret != PackageManager.PERMISSION_GRANTED)
                missingPermissions.add(permission);
        }

        if (missingPermissions.isEmpty())
        {
            mCallback.OnResult(permissions, true);
        }
        else
        {
            String[] fixedArray = new String[missingPermissions.size()];
            missingPermissions.toArray(fixedArray);

            ActivityCompat.requestPermissions(this, fixedArray, RC_ALL);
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
            case RC_ALL:
            {
                // If request is cancelled, the result arrays are empty.
                if (grantResults.length > 0 && grantResults[0] != PackageManager.PERMISSION_GRANTED)
                    ShowPermissionsFailedMessage(permissions);
                else
                    success = true;
            }
        }

        // only fire callback on success, otherwise we will have called ShowPermissionsFailedMessage()
        if (mCallback != null && success)
        {
            Log.d(TAG, "callback: true");
            mCallback.OnResult(permissions, true);
        }
    }

    private void ShowPermissionsFailedMessage(@NonNull String[] permissions)
    {
        Log.d(TAG, "ShowPermissionsMessage");

        if (Retry)
        {
            AlertDialog.Builder builder = new AlertDialog.Builder(this);
            builder.setMessage("Failed to acquire permissions");
            builder.setPositiveButton("Settings", (dialog, which) -> { dialog.dismiss(); PermissionsFailed_OpenSettings(permissions); });
            builder.setNegativeButton("Cancel",   (dialog, which) -> { dialog.dismiss(); PermissionsFailed_Cancel(permissions); } );
            builder.setOnCancelListener(dialog ->                        { dialog.dismiss(); PermissionsFailed_Cancel(permissions); } );
            builder.create().show();
        }
        else
        {
            Toast.makeText(this, "Failed to acquire permissions", Toast.LENGTH_SHORT).show();
            Log.d(TAG, "callback: false (no retry)");
        }
    }

    String[] mSettingsPermissions; // idk a way to get this in and out of the settings intent

    private void PermissionsFailed_OpenSettings(@NonNull String[] permissions)
    {
        Log.d(TAG, "Opening settings");

        mSettingsPermissions = permissions;

        // thanks https://stackoverflow.com/a/46387833
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        Uri uri = Uri.fromParts("package", getPackageName(), null);
        intent.setData(uri);
        startActivityForResult(intent, ACTIVITY_RESULT_SETTINGS); // note: we'll callback onActivityResult
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data)
    {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == ACTIVITY_RESULT_SETTINGS)
        {
            Log.d(TAG, "Settings result - retry");

            StartRequestingPermissions(mSettingsPermissions, mCallback);
        }
    }

    private void PermissionsFailed_Cancel(@NonNull String[] permissions)
    {
        if (mCallback != null)
        {
            Log.d(TAG, "callback: false (cancel)");

            mCallback.OnResult(permissions, false);
        }
    }
}
