package com.mappy.widgets.weather.activity;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.IdRes;
import androidx.annotation.LayoutRes;
import androidx.fragment.app.FragmentActivity;

import com.mappy.widgets.R;
import com.mappy.widgets.weather.forecast.Location;
import com.mappy.widgets.weather.widget.WeatherWidget;

import java.util.ArrayList;

public class LocationSelect
    extends FragmentActivity
{
    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        mWidgetId = getIntent().getIntExtra("widgetId", -1);

        setContentView(R.layout.weather_location_select);

        mListView = findViewById(R.id.loc_list);
        mListView.setOnItemClickListener(new AdapterView.OnItemClickListener()
        {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id)
            {
                mSelection = position;
            }
        });

        mLocations = Location.GetMutableLocations(this);
        mAdapter = new Adapter(this, R.layout.weather_location_select_row, R.id.loc_row_text, mLocations);
        mListView.setAdapter(mAdapter);

        Location chosenLocation = Location.Get(this, mWidgetId);
        for(Location searchLocation : mLocations)
            if (searchLocation.mGUID.equals(chosenLocation.mGUID))
            {
                int index = mLocations.indexOf(searchLocation);
                // neither method seems to set the selection :(
                //mListView.setSelection(index);
                mListView.setItemChecked(index, true);
                mSelection = index;
                //mAdapter.notifyDataSetChanged();
            }

        Button addButton = findViewById(R.id.loc_add_button);
        addButton.setOnClickListener(v -> { OnAddClicked(); });

        Button editButton = findViewById(R.id.loc_edit_button);
        editButton.setOnClickListener(v -> { OnEditClicked(); });

        Button deleteButton = findViewById(R.id.loc_delete_button);
        deleteButton.setOnClickListener(v -> { OnDeleteClicked(); });

        Button selectButton = findViewById(R.id.loc_select_button);
        selectButton.setOnClickListener(v -> { OnSelectClicked(); } );
    }

    @Override
    protected void onResume()
    {
        super.onResume();

        UpdateListView();
    }

    void UpdateListView()
    {
        mAdapter.notifyDataSetChanged();
    }

    // add: don't set any extras
    void OnAddClicked()
    {
        Intent intent = new Intent(this, LocationEdit.class);
        startActivity(intent);
    }

    // edit: set all extras
    void OnEditClicked()
    {
        if (mSelection != -1)
        {
            Location location = mAdapter.getItem(mSelection);
            Intent intent = new Intent(this, LocationEdit.class);
            intent.putExtra(LocationEdit.ExtraGuid, location.mGUID);
            intent.putExtra(LocationEdit.ExtraName, location.mName);
            intent.putExtra(LocationEdit.ExtraLat, location.mLat);
            intent.putExtra(LocationEdit.ExtraLon, location.mLon);
            startActivity(intent);
        }
    }

    void OnDeleteClicked()
    {
        if (mSelection != -1)
        {
            mLocations.remove(mSelection);
            Location.SaveLocations(this);

            UpdateListView();

            // TODO: there must be a better way
            //mListView.clearChoices();//mListView.setItemChecked(-1, true);//mListView.setSelection(-1); // doesn't work
            //mListView.requestLayout();//mAdapter.notifyDataSetChanged();
            mListView.setAdapter(mAdapter);
            mSelection = -1;
        }
    }

    void OnSelectClicked()
    {
        if (mSelection != -1)
        {
            Location location = mLocations.get(mSelection);
            if (location != null)
            {
                Location.Set(this, mWidgetId, location);
            }

            WeatherWidget.RecreateCacheForWidgetId(this, mWidgetId);

            finish();
        }
        else
            Toast.makeText(this, "No selection", Toast.LENGTH_SHORT).show(); // TODO: LOC
    }

    int mWidgetId;
    ArrayList<Location> mLocations;

    ListView mListView;
    Adapter mAdapter;
    int mSelection = -1;

    class Adapter extends ArrayAdapter<Location>
    {
        public Adapter(
                Context applicationContext,
                @LayoutRes int resource,
                @IdRes int textViewResourceId,
                ArrayList<Location> locations)
        {
            super(applicationContext, resource, textViewResourceId, locations);

            mInflater = LayoutInflater.from(applicationContext);
        }

        @Override
        public View getView(int position, View view, ViewGroup parent)
        {
            view = mInflater.inflate(R.layout.weather_location_select_row, null);

            Location location = getItem(position);
            String description = location.GetDescription();

            TextView textView = view.findViewById(R.id.loc_row_text);
            textView.setText(description);

            return view;
        }

        LayoutInflater mInflater;
    }
}
