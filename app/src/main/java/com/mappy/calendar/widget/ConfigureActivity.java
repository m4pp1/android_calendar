package com.mappy.calendar.widget;

import android.Manifest;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;

import com.mappy.calendar.common.Resurrector;
import com.mappy.calendar.widget.CalendarWidget;    // bad
import com.mappy.calendar.common.PermissionsRequiringActivity;

// thanks: https://developer.android.com/develop/ui/views/appwidgets/configuration#java
public class ConfigureActivity
    extends PermissionsRequiringActivity
    implements PermissionsRequiringActivity.Callback
{
    private static final String TAG = "ConfigureActivity";

    private int mWidgetId;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);

        //setContentView(R.layout.calendar_widget_config);

        FetchWidgetId();
        SetDefaultResult();

        String[] configurePermissions =
        {
            Manifest.permission.READ_CALENDAR,
        };
        StartRequestingPermissions(configurePermissions, this);
    }

    private void FetchWidgetId()
    {
        Intent intent = getIntent();
        Bundle extras = intent.getExtras();
        mWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
        if (extras != null)
        {
            mWidgetId = extras.getInt(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID);
        }
    }

    private void SetDefaultResult()
    {
        Intent intent = new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, mWidgetId);
        setResult(Activity.RESULT_CANCELED, intent);
    }

    // PermissionsRequiringActivity.Callback
    public void OnResult(String[] permissions, boolean success)
    {
        // probably you would normally want this true,
        // but i'm fine keeping the widget if permissions fail
        // as we handle this
        final boolean cancelOnNoPermissions = false;

        if (cancelOnNoPermissions && success == false)
        {
            // do nothing
            // the result set in SetDefaultResult() will remain
        }
        else
        {
            UpdateWidget();
            Succeed();
        }

        finish();
    }

    private void UpdateWidget()
    {
        // >> workaround: i've changed the action.MAIN activity in the manifest
        //    from CalendarActivity to ConfigureActivity.
        //    this is to address a bug:
        //    - launch creates a CalendarActivity. back calls onPause
        //    - clicking the widget opens what we create via SetClickIntent,
        //      which is also CalendarActivity
        //    - when we press back from that, it resumes the launch CalendarActivity
        //      so we end up having to press back again to get to the home screen
        //    - for what it's worth: each widget click causes that second CalendarActivity
        //      to onCreate, it doesn't get resumed
        //    change:
        //    - the resurrector code is actually very similar to the below code path,
        //      but avoids de-referencing the (null) result of getAppWidgetInfo()
        if (mWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID)
        {
            Resurrector.ResurrectWidgets(this);

            return;
        }
        // <<

        // deviate from the sample
        Context context = getApplicationContext();
        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);

        AppWidgetProviderInfo info = appWidgetManager.getAppWidgetInfo(mWidgetId);
        if (info.initialLayout == CalendarWidget.Layout)
            CalendarWidget.updateAppWidget(context, appWidgetManager, mWidgetId);
        else
            Log.d(TAG, "unrecognised layout type");
    }

    private void Succeed()
    {
        Intent resultValue = new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, mWidgetId);
        setResult(RESULT_OK, resultValue);
    }
}
