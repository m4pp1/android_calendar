package com.mappy.calendar.widget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.os.StrictMode;
import android.util.Log;

import com.mappy.calendar.R;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Iterator;

public class Weather_Widget
    extends AppWidgetProvider
{
    private static final String TAG = MainWidget.class.getName();
    public static int Layout = R.layout.weather_main;

    /*static class Leecher extends BroadcastReceiver
    {
        Context mContext;
        DownloadManager mDownloadManager;
        DownloadManager.Request mRequest;
        long mID;

        public Leecher(Context context)
        {
            Log.d(TAG, "Leecher ctor");

            String url = "https://gist.githubusercontent.com/stellasphere/9490c195ed2b53c707087c8c2db4ec0c/raw/76b0cb0ef0bfd8a2ec988aa54e30ecd1b483495d/descriptions.json";

            // File: https://developer.android.com/training/data-storage
            // DownloadManager sample: https://medium.com/@aungkyawmyint_26195/downloading-file-properly-in-android-d8cc28d25aca
            String fileName = "weather.json";
            File file = new File(context.getCacheDir(), fileName);
            mRequest = new DownloadManager.Request(Uri.parse(url))
                .setDestinationUri(Uri.fromFile(file));

            // Service lookup: https://stackoverflow.com/questions/40511806/download-manager-cannot-resolve-getsystemservice
            mDownloadManager = (DownloadManager) context.getSystemService(DOWNLOAD_SERVICE);
            mID = mDownloadManager.enqueue(mRequest);

            mContext = context;
            registerReceiver(
                context,
                this,
                new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                ContextCompat.RECEIVER_NOT_EXPORTED);
        }

        @Override
        public void finalize()
        {
            Log.d(TAG, "Leecher finalize");

            mContext.unregisterReceiver(this);
        }

        public void onReceive(Context context, Intent intent)
        {
            Log.d(TAG, "Leecher onReceive");

            long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
            if (id == mID)
            {
                Cursor cursor = mDownloadManager.query(new DownloadManager.Query().setFilterById(mID));
                if (cursor.moveToFirst())
                {
                    int statusColumn = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS);
                    if (statusColumn != -1)
                    {
                        int status = cursor.getInt(statusColumn);
                        if (status == DownloadManager.STATUS_SUCCESSFUL)
                        {

                        }
                    }
                }
            }
        }
    };*/


    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds)
    {
        // There may be multiple widgets active, so update all of them
        for (int appWidgetId : appWidgetIds)
        {
            AppWidgetProviderInfo info = appWidgetManager.getAppWidgetInfo(appWidgetId);
            if (info.initialLayout == Layout)
            {
                Log.d(TAG, "WeatherWidget.onUpdate" + Integer.toString(appWidgetId));
                updateAppWidget(context, appWidgetManager, appWidgetId);
            }

            Weather_Widget.updateAppWidget(context, appWidgetManager, appWidgetId);
        }
    }

    static boolean DownloadFile(Context context, String urlPath, String outputFileName)
    {
        try
        {
            URL url = new URL(urlPath);
            HttpURLConnection connection = (HttpURLConnection)url.openConnection();
            connection.setInstanceFollowRedirects(true);
            connection.setUseCaches(true);

            int status = connection.getResponseCode();
            int filesize = connection.getContentLength();

            InputStream inputStream = connection.getInputStream();

            File outputFile = new File(context.getCacheDir(), outputFileName);
            FileOutputStream outputStream = new FileOutputStream(outputFile);
            byte buffer[] = new byte[16384];
            int nRead, nTotal = 0;
            while( (nRead = inputStream.read(buffer)) != -1)
            {
                nTotal += nRead;
                outputStream.write(buffer, 0, nRead);
            }
            outputStream.close();

            return true;
        }
        catch(Exception e)
        {
            Log.d(TAG, "oof: " + e);
            return false;
        }
    }

    static String GetFilenameFromPath(String urlPath)
    {
        int index = urlPath.lastIndexOf('/');
        if (index < 0)
            return null;

        return urlPath.substring(index + 1);
    }

    static String LoadFileToString(Context context, String filename)
    {
        String json = null;
        try
        {
            File inputFile = new File(context.getCacheDir(), filename);
            InputStream is = new FileInputStream(inputFile);
            int size = is.available();
            byte[] buffer = new byte[size];
            is.read(buffer);
            is.close();
            json = new String(buffer, "UTF-8");
        }
        catch (IOException e)
        {
            Log.d(TAG, "oof: " + e);
            return null;
        }
        return json;
    }

    static boolean FileExists(Context context, String filename)
    {
        File file = new File(context.getCacheDir(), filename);
        return file.exists();
    }

    static void DownloadWeatherIcons(Context context)
    {
        // Get index
        String urlPath = "https://gist.githubusercontent.com/stellasphere/9490c195ed2b53c707087c8c2db4ec0c/raw/76b0cb0ef0bfd8a2ec988aa54e30ecd1b483495d/descriptions.json";
        String outputFileName = GetFilenameFromPath(urlPath);
        if (!FileExists(context, outputFileName))
        {
            DownloadFile(context, urlPath, outputFileName);
        }

        // Process index
        try
        {
            String jsonString = LoadFileToString(context, outputFileName);
            if (jsonString != null)
            {
                JSONObject json = new JSONObject(jsonString);
                if (json != null)
                {
                    Iterator<String> iter = json.keys();
                    while (iter.hasNext())
                    {
                        String key = iter.next();
                        JSONObject value = (JSONObject)json.get(key);
                        //Log.d(TAG, "key:" + key + " value:" + value);

                        String[] todKeys = { "day", "night" };
                        for(String todKey : todKeys)
                        {
                            JSONObject tod = value.getJSONObject(todKey);
                            if (tod != null)
                            {
                                String description = tod.getString("description");
                                String image = tod.getString("image");

                                // Cleartext HTTP traffic to ... not permitted
                                image = image.replace("http://", "https://");

                                Log.d(TAG, key + " todKey:" + todKey + " image:" + image);

                                // Get image
                                String imageFilename = GetFilenameFromPath(image);
                                if (!FileExists(context, imageFilename))
                                {
                                    boolean ok = DownloadFile(context, image, imageFilename);
                                    if (!ok)
                                        Log.d(TAG, "failed download: " + image);
                                }
                            }
                        }
                    }
                }
            }
        }
        catch(JSONException e)
        {
            Log.d(TAG, "oof: " + e);
        }
    }

    static void updateAppWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId)
    {
        Log.d(TAG, "weather updateAppWidget");

        //new Leecher(context);

        // apparently extreme evil
        StrictMode.ThreadPolicy policy = new StrictMode
            .ThreadPolicy.Builder().permitAll().build();
        StrictMode.setThreadPolicy(policy);

        DownloadWeatherIcons(context);

        //String packageName = context.getPackageName();
        //RemoteViews mMainView = new RemoteViews(packageName, R.layout.weather_main);
        //mMainView.removeAllViews(R.id.weather_main); // afaics this prevents duplicate adds
    }
}
