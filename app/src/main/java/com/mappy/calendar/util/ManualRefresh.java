package com.mappy.calendar.util;

import android.accounts.Account;
import android.accounts.AccountManager;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.provider.CalendarContract;
import android.util.Log;

import androidx.annotation.Nullable;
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

    Handler mHandler = null;
    AlertDialog mDialog;
}
