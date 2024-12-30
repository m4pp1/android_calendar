package com.mappy.widgets.weather.activity;

import android.Manifest;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.mappy.widgets.R;
import com.mappy.widgets.common.PermissionsRequiringActivity;
import com.mappy.widgets.weather.forecast.Location;
import com.mappy.widgets.weather.location.Request;

import java.util.ArrayList;

public class LocationEdit
    extends PermissionsRequiringActivity
    implements Request.Callback, PermissionsRequiringActivity.Callback
{
    public static final String ExtraGuid = "guid";
    public static final String ExtraName = "name";
    public static final String ExtraLat = "lat";
    public static final String ExtraLon = "lon";

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.weather_location_edit);

        mNameEdit = findViewById(R.id.loc_name_edit);
        mLatEdit = findViewById(R.id.loc_lat_edit);
        mLonEdit = findViewById(R.id.loc_lon_edit);

        TextView header = findViewById(R.id.loc_heading_add_edit);

        mGUID = getIntent().getStringExtra(ExtraGuid);
        if (mGUID == null)
        {
            header.setText(R.string.loc_heading_add);
            mLatEdit.setText("0");
            mLonEdit.setText("0");
        }
        else
        {
            header.setText(R.string.loc_heading_edit);

            String name = getIntent().getStringExtra(ExtraName);
            float lat = getIntent().getFloatExtra(ExtraLat, 0);
            float lon = getIntent().getFloatExtra(ExtraLon, 0);

            mNameEdit.setText(name);
            mLatEdit.setText(Float.toString(lat));
            mLonEdit.setText(Float.toString(lon));
        }

        Button findButton = findViewById(R.id.loc_find_button);
        findButton.setOnClickListener(v -> { OnFindClicked(); });

        Button saveButton = findViewById(R.id.loc_save_button);
        saveButton.setOnClickListener(v -> { OnSaveClicked(); });

        Button showButton = findViewById(R.id.loc_show_button);
        showButton.setOnClickListener(v-> { OnShowClicked(); });
    }

    void OnSaveClicked()
    {
        String newName = mNameEdit.getText().toString();
        if (newName.length() > 0)
        {
            try
            {
                float newLat = Float.parseFloat(mLatEdit.getText().toString());
                float newLon = Float.parseFloat(mLonEdit.getText().toString());

                ArrayList<Location> locations = Location.GetMutableLocations(this);
                if (mGUID == null)
                {
                    // add
                    Location location = new Location(newName, newLat, newLon, null);
                    locations.add(location);
                }
                else
                {
                    // edit
                    for(Location location : locations)
                    {
                        if (location.mGUID.equals(mGUID))
                        {
                            location.mName = newName;
                            location.mLat = newLat;
                            location.mLon = newLon;
                        }
                    }
                }
                Location.SaveLocations(this);

                // pop back to previous activity
                finish();
            }
            catch(NumberFormatException e)
            {
                Toast.makeText(this, e.toString(), Toast.LENGTH_SHORT).show(); // TODO: LOC
            }
        }
        else
            Toast.makeText(this, "No name specified", Toast.LENGTH_SHORT).show(); // TODO: LOC
    }

    void OnFindClicked()
    {
        String[] permissions =
        {
            Manifest.permission.ACCESS_COARSE_LOCATION,
        };
        StartRequestingPermissions(permissions, this);
    }

    // PermissionsRequiringActivity.Callback
    public void OnResult(boolean success)
    {
        new Request(this, this, this);
    }

    // implement weather.location.Request
    @Override
    public void OnLocation(float lat, float lon, String errorOrNull)
    {
        if (errorOrNull == null)
        {
            mLatEdit.setText(Float.toString(lat));
            mLonEdit.setText(Float.toString(lon));
        }
        else
        {
            Toast.makeText(this, "Failed to acquire location: " + errorOrNull, Toast.LENGTH_SHORT).show();
        }
    }

    private void OnShowClicked()
    {
        try
        {
            float lat = Float.parseFloat(mLatEdit.getText().toString());
            float lon = Float.parseFloat(mLonEdit.getText().toString());

            // https://developers.google.com/maps/documentation/urls/android-intents
            // - my sdk 28 came without google play store support enabled
            //   (see PlayStore.enabled in your avd device details)
            // - so when we launch google maps it says its out of date
            //   but cannot update itself
            // - to fix, follow the process here: https://stackoverflow.com/a/62680014
            //   note to be able to see the play store in the link,
            //   in sdk manager you need to 'show package details'
            Uri gmmIntentUri = Uri.parse("geo:" + lat + "," + lon);
            Intent mapIntent = new Intent(Intent.ACTION_VIEW, gmmIntentUri);
            mapIntent.setPackage("com.google.android.apps.maps");
            if (mapIntent.resolveActivity(getPackageManager()) != null)
            {
                startActivity(mapIntent);
            }
        }
        catch(NumberFormatException e)
        {
            Toast.makeText(this, e.toString(), Toast.LENGTH_SHORT).show(); // TODO: LOC
        }
    }

    String mGUID;
    EditText mNameEdit, mLatEdit, mLonEdit;
}
