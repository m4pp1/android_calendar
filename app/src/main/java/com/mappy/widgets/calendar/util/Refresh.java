package com.mappy.widgets.calendar.util;

import android.accounts.Account;
import android.accounts.AccountManager;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.provider.CalendarContract;
import android.util.Log;

import java.util.ArrayList;
import java.util.Arrays;

public class Refresh implements Runnable
{
    private static final String TAG = "Cal.Refresh";

    public interface Callback
    {
        void RefreshCompleted(boolean success);
    }

    public Refresh(Context context, Callback callback)
    {
        mCallback = callback;

        // - refreshing: https://stackoverflow.com/a/38833951
        // - getAccounts() returning empty: https://stackoverflow.com/a/49894280
        //   note that you need READ_CONTACTS not GET_ACCOUNTS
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
        mAuthority = CalendarContract.AUTHORITY;
        mWaitingAccounts = new ArrayList<>(Arrays.asList(AccountManager.get(context).getAccounts()));

        for (Account account : mWaitingAccounts) {
            Log.d(TAG, "Refreshing calendars for: " + account);

            Bundle extras = new Bundle();
            extras.putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true);
            extras.putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true); // new
            ContentResolver.requestSync(account, mAuthority, extras);
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setMessage("Synchronising ...");
        builder.setNegativeButton("Cancel", (dialog, which) -> { Cancel(); } );
        builder.setOnCancelListener(dialog ->                      { Cancel(); } );
        mDialog = builder.create();
        mDialog.show();

        mHandler = new Handler();
        RequeueTimer();
    }

    @Override
    public void run()
    {
        ArrayList<Account> removeAccounts = new ArrayList<>();
        int numPending = 0, numActive = 0;
        for (Account account : mWaitingAccounts)
        {
            if (ContentResolver.isSyncPending(account, mAuthority))
                numPending++;
            else if (ContentResolver.isSyncActive(account, mAuthority))
                numActive++;
            else
                removeAccounts.add(account);
        }

        for (Account account : removeAccounts)
            mWaitingAccounts.remove(account);

        if (numPending == 0 && numActive == 0)
        {
            Completed(true);
        }
        else
        {
            String status = "";

            if (numPending > 0)
                status += numPending + " pending";

            if (numActive > 0)
            {
                if (status.length() > 0)
                    status += " ";
                status += numActive + " active";
            }

            mDialog.setMessage("Synchronising ...\n" + status);
            Log.d(TAG, status);

            RequeueTimer();
        }
    }

    public void Cancel()
    {
        Completed(false);
    }

    void Completed(boolean success)
    {
        for(Account account : mWaitingAccounts)
            ContentResolver.cancelSync(account, mAuthority);
        mWaitingAccounts.clear();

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

    Handler mHandler;
    AlertDialog mDialog;
}
