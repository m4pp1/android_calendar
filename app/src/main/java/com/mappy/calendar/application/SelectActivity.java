package com.mappy.calendar.application;

import android.Manifest;
import android.accounts.Account;
import android.accounts.AccountManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ListView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.FragmentActivity;
import androidx.loader.content.CursorLoader;
import androidx.loader.content.Loader;

import com.google.android.gms.common.AccountPicker;
import com.mappy.calendar.R;
import com.mappy.calendar.common.PermissionsRequiringActivity;
import com.mappy.calendar.util.CalendarChangedHook;
import com.mappy.calendar.util.CalendarPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class SelectActivity
    extends PermissionsRequiringActivity
    implements Loader.OnLoadCompleteListener<Cursor>,
        CalendarChangedHook.Callback
{
    private static final String TAG = "Select.Activity";
    private static final int ACTIVITY_RESULT_CHOSEN_ACCOUNT = 1000;
    private static final String[] readAccountsPermissions = { Manifest.permission.READ_CONTACTS };

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.select);

        Toolbar toolbar = findViewById(R.id.prefs_toolbar);
        setSupportActionBar(toolbar);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        mCalendarsListView = findViewById(R.id.prefs_calendars_list);

        Button findButton = findViewById(R.id.prefs_read_accounts);
        findButton.setOnClickListener(this::Find);

        Button gmsButton = findViewById(R.id.prefs_gms_add);
        gmsButton.setOnClickListener(this::GMS);

        Button saveButton = findViewById(R.id.prefs_save_button);
        saveButton.setOnClickListener(this::SaveSettings);
    }

    @Override
    public void onPause()
    {
        super.onPause();
        Log.d(TAG, "onPause");

        CalendarChangedHook.Unsubscribe(this);
    }

    @Override
    protected void onResume()
    {
        super.onResume();
        Log.d(TAG, "onResume");

        // CalendarActivity subscribes in onCreate/onDestroy. judging by debugs
        // that approach doesn't help with the issue described in onActivityResult()
        // so i'll stick with this, as it feels less odd
        CalendarChangedHook.Subscribe(this);
        Refresh();
    }

    // CalendarChangedHook.Callback
    @Override
    public void OnCalendarChanged()
    {
        Log.d(TAG, "OnCalendarChanged");
        Refresh();
    }

    // toolbar
    @Override
    public boolean onSupportNavigateUp()
    {
        onBackPressed();
        return true;
    }

    //
    // find (request all accounts)
    // - pro: simple
    // - con: requires Manifest.permission.READ_CONTACTS in manifest & check/request code.
    //        although we don't use much, imo this is a needlessly coarse permission.
    //        however, it is at least only use on demand.
    //

    void Find(View view)
    {
        StartRequestingPermissions(readAccountsPermissions, this::OnPermissionsResult);
    }

    void OnPermissionsResult(String[] permissions, boolean success)
    {
        if (Arrays.equals(permissions, readAccountsPermissions))
        {
            if (success)
            {
                Toast.makeText(this, getString(R.string.select_notify_read_accounts_added), Toast.LENGTH_SHORT).show();
                Refresh();
            }
            // else: we already showed a message
        }
        else
        {
            // fallback: during debugging i've requested multiple permissions and not got identical array results
            Log.d(TAG, "callback for unexpected permissions: " + Arrays.toString(permissions));
        }
    }

    //
    // gms
    // - pro: no permission requirements
    // - con: dependency on com.google.android.gms:play-services-basement:18.10.0 (fortunately: tiny)
    // - con: only one account at a time
    // - con: asks account each time (strictly: based on setAlwaysShowAccountPicker)
    // note:
    // - once you have done this, the account will be visible to AccountManager.get(context).getAccounts()
    //

    void GMS(View view)
    {
        Intent chooseCalendarIntent = CreateIntent(this);
        startActivityForResult(chooseCalendarIntent, ACTIVITY_RESULT_CHOSEN_ACCOUNT);
    }

    Intent CreateIntent(FragmentActivity context)
    {
        AccountPicker.AccountChooserOptions.Builder optionsBuilder = new AccountPicker.AccountChooserOptions.Builder();
        optionsBuilder.setAllowableAccountsTypes(Collections.singletonList("com.google"));
        optionsBuilder.setAlwaysShowAccountPicker(true);

        AccountPicker.AccountChooserOptions options = optionsBuilder.build();
        return AccountPicker.newChooseAccountIntent(options);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data)
    {
        super.onActivityResult(requestCode, resultCode, data);

        switch (requestCode)
        {
            case ACTIVITY_RESULT_CHOSEN_ACCOUNT:
                Log.d(TAG, "onActivityResult");
                if (data != null && data.getExtras() != null)
                {
                    Bundle bundle = data.getExtras();
                    String accountName = bundle.getString(AccountManager.KEY_ACCOUNT_NAME);
                    String accountType = bundle.getString(AccountManager.KEY_ACCOUNT_TYPE);

                    // quirk:
                    // - there can still be a several second lag between the add we triggered
                    //   and those calendars being visible to LoadCalendars().
                    // - onResume is called immediately after onActivityResult,
                    //   so isn't a significantly better place than here to refresh,
                    //   but it feels more sensible
                    // - as a concession to the lag we hook CalendarChangedHook.
                    //   it's still laggy, but is at least consistent with the rest of the app
                    String text = getString(R.string.select_notify_gms_added, accountName);
                    Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
                }
                else
                    Toast.makeText(this, getString(R.string.select_error_gms_no_account_chosen), Toast.LENGTH_SHORT).show();
                break;
        }
    }

    //
    //
    //

    void SaveSettings(View view)
    {
        ArrayList<String> disabledCalendars = new ArrayList<>();
        for(CalendarDef calendarDef : mCalendars)
            if (!calendarDef.mEnabled)
                disabledCalendars.add(calendarDef.mName);
        CalendarPreferences.SetDisabledCalendars(this, disabledCalendars);

        onBackPressed();
    }

    void Refresh()
    {
        // for the sake of simplicity, we'll just reload all the calendars
        LoadCalendars();
    }

    void LoadCalendars()
    {
        String[] EVENT_PROJECTION = new String[]
        {
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME
        };
        Uri.Builder uriBuilder = CalendarContract.Calendars.CONTENT_URI.buildUpon();
        Uri uri = uriBuilder.build();
        CursorLoader cursorLoader = new CursorLoader(this, uri, EVENT_PROJECTION, null, null, null);
        cursorLoader.registerListener(0, this);
        cursorLoader.startLoading();
    }

    // Loader.OnLoadCompleteListener<Cursor>
    @Override
    public void onLoadComplete(@NonNull Loader<Cursor> loader, Cursor data)
    {
        // iterate calendars from google calendar api
        List<String> disabledCalendars = CalendarPreferences.GetDisabledCalendars(this);
        Log.d(TAG, "Dumping calendars");
        mCalendars.clear();
        while (data.moveToNext())
        {
            long calendarId = data.getLong(0);
            String title = data.getString(1);
            String account = data.getString(2);

            Log.d(TAG, "- " + calendarId + ": " + title);

            CalendarDef calendarDef = new CalendarDef();
            calendarDef.mID = calendarId;
            calendarDef.mName = title;
            calendarDef.mEnabled = !disabledCalendars.contains(title);
            calendarDef.mRefreshable = false;
            calendarDef.mAccount = account;
            mCalendars.add(calendarDef);
        }
        loader.unregisterListener(this);
        loader.cancelLoad();
        loader.stopLoading();
        loader.reset();

        // - refreshing with ContentResolver.requestSync works on 'Account's
        // - each has a hidden member 'accessId' so you can't just construct them from name and type
        //   (which incidentally is stable across reboots, but not across devices and
        //    is also invalid if the account is removed and re-added)
        // - we could try to persist that data, but the simpler option is to have the refresh code
        //   just iterate all the calendars it can see via the following AccountManager call.
        // - by default Android will return no data from getAccounts().
        //   an app can request access to calendars by one of the two means this class implements
        Account[] accessibleAccounts = AccountManager.get(this).getAccounts();
        for(Account account : accessibleAccounts)
        {
            String accountName = account.name;
            for (CalendarDef calendar : mCalendars)
                if (calendar.mAccount.equals(accountName))
                    calendar.mRefreshable = true;
        }

        if (accessibleAccounts.length == 0)
            Toast.makeText(this, getString(R.string.select_error_no_accounts_found), Toast.LENGTH_SHORT).show();

        mCalendarsListView.setAdapter(new CalendarAdapter(this, R.layout.select_calendar_row, mCalendars));
    }

    // bare-bones adapter
    class CalendarAdapter extends ArrayAdapter<CalendarDef>
    {
        public CalendarAdapter(@NonNull Context context, int resource, ArrayList<CalendarDef> events)
        {
            super(context, resource, events);
        }

        @NonNull
        @Override
        public View getView(int position, View view, @NonNull ViewGroup parent)
        {
            View calendarView = getLayoutInflater().inflate(R.layout.select_calendar_row, null);

            CalendarDef calendarDef = getItem(position);

            CheckBox checkBox = calendarView.findViewById(R.id.prefs_calendar_row_checkbox);
            checkBox.setText(calendarDef.mName);
            checkBox.setChecked(calendarDef.mEnabled);
            int paintFlags = checkBox.getPaintFlags();
            if (calendarDef.mRefreshable)
                paintFlags &= Paint.STRIKE_THRU_TEXT_FLAG;
            else
                paintFlags |= Paint.STRIKE_THRU_TEXT_FLAG;
            checkBox.setPaintFlags(paintFlags);
            checkBox.setOnCheckedChangeListener(
                    (compoundButton, checked) ->
                        {
                        calendarDef.mEnabled = checked;
                        });

            return calendarView;
        }
    }

    ListView mCalendarsListView;
    static class CalendarDef
    {
        long mID;
        String mName;
        String mAccount;
        boolean mEnabled;
        boolean mRefreshable;
    }
    ArrayList<CalendarDef> mCalendars = new ArrayList<>();
}
