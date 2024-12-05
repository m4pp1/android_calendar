package com.mappy.calendar.widget;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.fragment.app.FragmentActivity;

import com.mappy.calendar.R;
import com.mappy.calendar.common.PermissionsRequiringActivity;

// thanks: https://developer.android.com/develop/ui/views/appwidgets/configuration#java
public class ConfigureActivity
    extends PermissionsRequiringActivity
    implements PermissionsRequiringActivity.Callback
{
    private int mWidgetId;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.widget_config);

        FetchWidgetId();
        SetDefaultResult();

        StartRequestingPermissions(this);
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
    public void OnResult(boolean success)
    {
        // probably you would normally want this true,
        // but i'm fine keeping the widget if permissions fail
        // as we handle this
        boolean cancelOnNoPermissions = false;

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
        // deviate from the sample
        Context context = getApplicationContext();
        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
        MainWidget.updateAppWidget(context, appWidgetManager, mWidgetId);
    }

    private void Succeed()
    {
        Intent resultValue = new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, mWidgetId);
        setResult(RESULT_OK, resultValue);
    }
}
