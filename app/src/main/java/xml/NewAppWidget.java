package xml;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RemoteViews;
import android.widget.TextView;

import com.example.mappy.myfirstapp.R;

/**
 * Implementation of App Widget functionality.
 */
public class NewAppWidget extends AppWidgetProvider
{
    private static final String TAG = NewAppWidget.class.getName();

    static void updateAppWidget(Context context, AppWidgetManager appWidgetManager,
                                int appWidgetId)
    {
        Log.d(TAG, "updateAppWidget");

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget);

        for(int i=0;i<7;i++)
        {
            RemoteViews dayView = new RemoteViews(context.getPackageName(), R.layout.day_fragment);
            dayView.setTextViewText(R.id.dow, "HELLO");
            dayView.setTextViewText(R.id.dom, Integer.toString(i));
            dayView.setTextViewText(R.id.event1, "event1");
            dayView.setTextViewText(R.id.event2, "event2");

            views.addView(R.id.widget_layout, dayView);
        }

        // Instruct the widget manager to update the widget
        appWidgetManager.updateAppWidget(appWidgetId, views);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds)
    {
        // There may be multiple widgets active, so update all of them
        for (int appWidgetId : appWidgetIds)
        {
            updateAppWidget(context, appWidgetManager, appWidgetId);
        }
    }

    @Override
    public void onEnabled(Context context)
    {
        // Enter relevant functionality for when the first widget is created
    }

    @Override
    public void onDisabled(Context context)
    {
        // Enter relevant functionality for when the last widget is disabled
    }
}

