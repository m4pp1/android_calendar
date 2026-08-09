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

    // make Accounts visible in AccountManager via explicitly picking them
    // (other option is requesting Manifest.permission.READ_CONTACTS, see elsewhere)
    static public class GMS
    {
        static public Intent CreateIntent(FragmentActivity context, boolean alwaysShowPicker)
        {
            AccountPicker.AccountChooserOptions.Builder optionsBuilder = new AccountPicker.AccountChooserOptions.Builder();
            optionsBuilder.setAllowableAccountsTypes(Arrays.asList("com.google"));
            optionsBuilder.setAlwaysShowAccountPicker(alwaysShowPicker);
            AccountPicker.AccountChooserOptions options = optionsBuilder.build();
            return AccountPicker.newChooseAccountIntent(options);
        }

        static public String GetAccountNameFromResult( Bundle bundle )
        {
            String accountName = bundle.getString(AccountManager.KEY_ACCOUNT_NAME);
            String accountType = bundle.getString(AccountManager.KEY_ACCOUNT_TYPE);

            return accountName;
        }
    }


    // note: non-static class to simplify callback
    // TODO: see how similar is this to CalendarChangedHook, which is already being used in several other places.
    //       if it's genuinely better then we could maybe replace that?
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
        ArrayList<Account> chosenAccounts;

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

        // - all responsibility for getting a good list of accounts delegated to SelectActivity,
        //   we'll simply enumerate whatever we can see
        // - previously i tracked process with android.permission.READ_SYNC_STATS via
        //   ContentResolver.isSyncPending() and ContentResolver.isSyncActive(),
        //   which we can either call directly or from callbacks in a SyncStatusObserver.
        //   this seemed either unreliable or incredibly slow, so i switched to what we have here
        mWaitingAccounts = chosenAccounts;
        mAuthority = CalendarContract.AUTHORITY;

        boolean isMasterSyncOn = ContentResolver.getMasterSyncAutomatically();
        if (!isMasterSyncOn)
            Log.e(TAG, "master sync not on");

        if (mWaitingAccounts.isEmpty())
        {
            AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setMessage("No accounts found. Accounts can be added in Preferences");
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
        String status = "";
        boolean requeue = true;

        if (mSuccess)
        {
            if (mCooldown > 0)
            {
                status = "Received some data.\nWaiting for cooldown: " + mCooldown;
                mCooldown--;
            }
            else
            {
                status = "Cooldown complete";
                Completed(true);
                requeue = false;
            }
        }
        else
            status = "Waiting for data";

        mDialog.setMessage("Synchronising ...\n" + status);
        Log.d(TAG, status);

        if (requeue)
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
