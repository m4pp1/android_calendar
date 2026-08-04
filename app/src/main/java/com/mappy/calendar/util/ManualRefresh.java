package com.mappy.calendar.util;

import static android.content.pm.PackageManager.PERMISSION_GRANTED;

import android.accounts.Account;
import android.accounts.AccountManager;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.CalendarContract;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import com.google.android.gms.common.AccountPicker;

import java.util.ArrayList;
import java.util.Arrays;

// manually refresh calendar data
// idk why they make this so hellishly slow
// could move process to taskbar, but imo user still needs to wait for it
public class ManualRefresh implements Runnable
{
    private static final String TAG = "Cal.Refresh";

    public interface Callback
    {
        void RefreshCompleted(boolean success);
    }

    public static boolean AnyAccounts(Context context)
    {
        return AccountManager.get(context).getAccounts().length > 0;
    }

    //
    // interface option 1: choose an account using this static method
    // - pro: no permission requirements
    // - con: dependency on com.google.android.gms:play-services-basement:18.10.0
    // - con: only one account
    // - con: asks account each time
    // note:
    // - once you have done this, the account will be visible to AccountManager.get(context).getAccounts()
    //
    // create:
    //   Intent intent = Refresh.CreateIntent(this);
    //   startActivityForResult(chooseCalendarIntent, SOME_ACTIVITY_RESULT_ID );
    // in your void onActivityResult(int requestCode, int resultCode, Intent data):
    //   String account = GetAccountFilterFromIntent( data.getExtras() );
    //   new Refresh( this, this, account);

    static public Intent CreateIntent(FragmentActivity context, boolean alwaysShowPicker)
    {
        AccountPicker.AccountChooserOptions.Builder optionsBuilder = new AccountPicker.AccountChooserOptions.Builder();
        optionsBuilder.setAllowableAccountsTypes(Arrays.asList("com.google"));
        optionsBuilder.setAlwaysShowAccountPicker(alwaysShowPicker);
        AccountPicker.AccountChooserOptions options = optionsBuilder.build();
        return AccountPicker.newChooseAccountIntent(options);
    }

    static public String GetAccountFilterFromIntent( Bundle bundle )
    {
        String accountName = bundle.getString(AccountManager.KEY_ACCOUNT_NAME);
        String accountType = bundle.getString(AccountManager.KEY_ACCOUNT_TYPE);

        return accountName;
    }

    //
    // interface option 2: use all accounts
    // - pro: simple
    // - con: requires Manifest.permission.READ_CONTACTS in manifest & check/request code.
    //        although we don't use much, imo this is a needlessly coarse permission
    //
    // once you have confirmed you have the permission, call Refresh(this, this, null)
    //

    // note: non-static class to simplify callback
    class MyContentObserver extends ContentObserver
    {
        public MyContentObserver(Handler handler)
        {
            super(handler);
        }

        @Override
        public void onChange(boolean selfChange)
        {
            super.onChange(selfChange);
            Log.d(TAG, "AnotherObserver.onChange(" + selfChange + ")");
        }

        public void onChange(boolean selfChange, Uri uri)
        {
            super.onChange(selfChange, uri);
            Log.d(TAG, "AnotherObserver.onChange(" + selfChange + "," + uri + ")");

            CalendarChangeDetected();
        }
    }

    public ManualRefresh(Context context, Callback callback, @Nullable String accountFilter)
    {
        mCallback = callback;

        // apply filter
        ArrayList<Account> chosenAccounts = new ArrayList<>();

        Account[] accessibleAccounts = AccountManager.get(context).getAccounts(); // see note below if this returns 0
        if (accountFilter == null)
            chosenAccounts = new ArrayList<>(Arrays.asList(accessibleAccounts));
        else
        {
            chosenAccounts = new ArrayList<>();
            for(Account account : accessibleAccounts)
                if (account.name.equals(accountFilter))
                    chosenAccounts.add(account);
        }

        // sanity check:
        if ( ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_SYNC_STATS ) != PERMISSION_GRANTED)
            Log.e(TAG, "missing READ_SYNC_STATS permission");

        mContext = context;
        mContentObserver = new MyContentObserver(new Handler(Looper.getMainLooper()));
        context.getContentResolver().registerContentObserver(CalendarContract.Events.CONTENT_URI, true, mContentObserver);

        // - refreshing: https://stackoverflow.com/a/38833951
        // - getAccounts() returning empty: https://stackoverflow.com/a/49894280
        //   note that you need READ_CONTACTS not GET_ACCOUNTS
        //   or to make accounts visible via AccountPicker, see above
        // - progress: https://stackoverflow.com/questions/8227429/android-how-to-get-notified-when-sync-finishes-when-requesting-a-sync-with-co
        //   or https://stackoverflow.com/questions/9433674/get-notified-when-requestsync-function-completed
        //   this also needs READ_SYNC_STATS in your manifest (but you'd don't need to check/request it.
        //   i got callbacks to SyncStatusObserver at all, but if i check pending and active status
        //   i can see it go through those states
        //   clearly a blocking approach is not ideal, but it's a start
        // these things looked like they should be possible but didn't appear to work
        // - AccountManager.get(this).getAccountsByType() with variously
        //   CalendarContract.AUTHORITY, CalendarContract.Calendars.CONTENT_URI.getAuthority()
        //   AccountManager.get(this).getAccountsByType(CalendarAuthority)
        // - instead of calling getAccounts() which needs an additional (imo weirdly broad)
        //   permission, i think you should be able to iterate calendars per Week.IterateCalendars
        //   and the key CalendarContract.Calendars.OWNER_ACCOUNT.
        //   then 'new'-ing an Account from <an authority> and that account, these look the same
        //   but afaics it doesn't work
        mWaitingAccounts = chosenAccounts;
        mAuthority = CalendarContract.AUTHORITY;

        boolean isMasterSyncOn = ContentResolver.getMasterSyncAutomatically();
        if (!isMasterSyncOn)
            Log.e(TAG, "master sync not on");

        if (mWaitingAccounts.size() == 0)
        {
            AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setMessage("No accounts found");
            builder.setPositiveButton("Ok", (dialog, which) -> { Cancel(); } );
            builder.setCancelable(false);
            mDialog = builder.create();
            mDialog.show();
        }
        else
        {
            for (Account account : mWaitingAccounts) {
                Log.d(TAG, "Refreshing calendars for: " + account);

                // sanity check
                if (ContentResolver.getIsSyncable(account, mAuthority) <= 0)
                    Log.e(TAG, "Account not syncable " + account);

                //if (!ContentResolver.getSyncAutomatically(account, mAuthority))
                //    Log.e(TAG, "Account has been disabled from automatic syncing " + account);

                // kill any in-progress sync, so we definitely detect our manual one
                ContentResolver.cancelSync(account, mAuthority);

                Bundle extras = new Bundle();
                extras.putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true);
                extras.putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true); // new
                // apparently in API 23+ due to doze mode, we require this to ignore local backoff/throttling timers
                extras.putBoolean(ContentResolver.SYNC_EXTRAS_IGNORE_BACKOFF, true);
                extras.putBoolean(ContentResolver.SYNC_EXTRAS_IGNORE_SETTINGS, true);

                // debug: you can test cancel button by removing this line
                ContentResolver.requestSync(account, mAuthority, extras);
            }

            AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setMessage("Synchronising ...");
            builder.setNegativeButton("Cancel", (dialog, which) -> { Cancel(); } );
            builder.setOnCancelListener(dialog -> { Cancel(); } );
            mDialog = builder.create();
            mDialog.show();

            mHandler = new Handler();
            RequeueTimer();
        }
    }

    @Override
    public void run()
    {
        if (mSuccess)
        {
            if (mCooldown > 0)
            {
                Log.d(TAG, "Waiting for cooldown to drop to 0: " + mCooldown);
                mCooldown--;
            }
            else
            {
                Log.d(TAG, "Cooldown complete");
                Completed(true);
                return; // don't requeue
            }
        }

        Log.d(TAG, "Synchronising ...");
        RequeueTimer();
    }

    void CalendarChangeDetected()
    {
        mSuccess = true;

        // - we'll generally get a series of events (4 for me)
        //   if we abort on the first, the sync isn't complete yet
        // - as a mitigation, don't want to complete until we've run
        //   a few ticks without any
        //   ie. restart the cooldown each time we get one
        mCooldown = 4;
    }

    public void Cancel()
    {
        Completed(false);
    }

    void Completed(boolean success)
    {
        mContext.getContentResolver().unregisterContentObserver(mContentObserver);
        mContentObserver = null;
        mContext = null;

        for(Account account : mWaitingAccounts)
            ContentResolver.cancelSync(account, mAuthority);
        mWaitingAccounts.clear();

        if (mHandler != null)
            mHandler.removeCallbacks(this);

        mDialog.dismiss();

        mCallback.RefreshCompleted(success);
    }

    void RequeueTimer()
    {
        mHandler.postDelayed(this, 500);
    }

    Callback mCallback;
    String mAuthority;
    ArrayList<Account> mWaitingAccounts;
    MyContentObserver mContentObserver;
    Context mContext;

    Handler mHandler = null;
    boolean mSuccess = false;
    int mCooldown = 0;
    AlertDialog mDialog;
}
