package com.mappy.widgets.weather.widget;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import androidx.annotation.IdRes;

import com.mappy.widgets.R;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Objects;

public class WeatherIcons
{
    private static final String TAG = "Weather.Icons";
    private static boolean Debug = false;

    static public class Key
    {
        public int     mCode;
        public boolean mNight;

        @Override public boolean equals(Object other)
        {
            Key otherKey = (Key)other;
            return
                mCode  == otherKey.mCode &&
                mNight == otherKey.mNight;
        }

        @Override
        public int hashCode()
        {
            return Objects.hash(mCode, mNight);
        }
    }

    static public class Condition
    {
        String mText;
        String mFilename;
        Bitmap mBitmap;
        int mResource;
    };

    public interface Callback
    {
        void Completed(HashMap<Key, Condition> conditions);
    };
    Callback mCallback;

    public WeatherIcons(Context context, Callback callback)
    {
        mCallback = callback;

        Thread thread = new Thread(() ->
        {
            long start = System.currentTimeMillis();

            HashMap<Key, Condition> conditions = DownloadWeatherIcons(context);

            long time = System.currentTimeMillis() - start;
            Log.d(TAG, "Downloaded icons in " + Long.toString(time) + "ms");

            mCallback.Completed(conditions);
        });
        thread.start();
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

    static class BitmapCache
    {
        HashMap<String, Bitmap> bitmapCache = new HashMap<String, Bitmap>();

        public Bitmap Fetch(Context context, String imageFilename)
        {
            if (bitmapCache.containsKey(imageFilename))
            {
                return bitmapCache.get(imageFilename);
            }

            String pathedFilename = context.getCacheDir() + "/" + imageFilename;
            Bitmap unprocessedBitmap = BitmapFactory.decodeFile(pathedFilename);
            Bitmap bitmap = Crop(unprocessedBitmap);

            bitmapCache.put(imageFilename, bitmap);

            return bitmap;
        }

        public int GetSize()
        {
            return bitmapCache.size();
        }

        Bitmap Crop(Bitmap unprocessedBitmap)
        {
            int input_size = 100; // image dimension
            int valid_size = 66;  // used area at the centre of that image
            int offset = (input_size - valid_size) / 2;

            return Bitmap.createBitmap(unprocessedBitmap, offset, offset, valid_size, valid_size);
        }
    }

    HashMap<Key, Condition> DownloadWeatherIcons(Context context)
    {
        HashMap<Key, Condition> conditions = new HashMap<>();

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
            BitmapCache bitmapCache = new BitmapCache();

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
                                // - we can use the below hack, but it fails on early android versions
                                // - i plumped for adding usesCleartextTraffic to the manifest
                                //   as this has the lowest android version requirement
                                // - see: https://stackoverflow.com/questions/45940861/android-8-cleartext-http-traffic-not-permitted
                                //image = image.replace("http://", "https://");
                                // this fails on some

                                if (Debug)
                                    Log.d(TAG, key + " todKey:" + todKey + " image:" + image);

                                // Get image
                                String imageFilename = GetFilenameFromPath(image);
                                boolean ok = true;
                                if (!FileExists(context, imageFilename))
                                {
                                    ok = DownloadFile(context, image, imageFilename);
                                    if (!ok)
                                        Log.d(TAG, "failed download: " + image);
                                }

                                // Write
                                Key outKey = new Key();
                                boolean day = (todKey == "day");
                                outKey.mCode = Integer.valueOf(key);
                                outKey.mNight = !day;

                                Condition condition = new Condition();
                                condition.mText = description;
                                condition.mFilename = imageFilename;
                                condition.mBitmap = bitmapCache.Fetch(context, imageFilename);
                                condition.mResource = GetWeatherResource(day, imageFilename);
                                conditions.put(outKey, condition);
                            }
                        }
                    }
                }
            }

            int numCond = conditions.size();
            int numBitmaps = bitmapCache.GetSize();
            Log.d(TAG, "numBitmaps=" + Integer.toString(numBitmaps) + " numCond=" + Integer.toString(numCond));
        }
        catch(JSONException e)
        {
            Log.d(TAG, "oof: " + e);
        }

        return conditions;
    }

    // mappings from filenames obseved in descriptions.json
    // to cc0 icons from https://github.com/amedia/meteo-icons
    // performed by hand
    // TODO: Attribution and probably rework to remove descriptions.json lookup altogether
    private static int GetWeatherResource(boolean day, String filename)
    {
        int imageIndex = Integer.valueOf(filename.substring(0,2));
        if (day)
        {
            switch(imageIndex)
            {
                case  1: return R.drawable.weather_d_01; // clear
                case  2: return R.drawable.weather_d_03; // partly cloudy
                case  3: return R.drawable.weather_d_04; // cloudy
                case  9: return R.drawable.weather_d_09; // drizzle
                case 10: return R.drawable.weather_d_10; // rain
                case 11: return R.drawable.weather_d_11; // thunder
                case 13: return R.drawable.weather_d_49; // frost
                case 50: return R.drawable.weather_d_15; // fog
            }
        }
        else
        {
            switch(imageIndex)
            {
                case  1: return R.drawable.weather_n_01;
                case  2: return R.drawable.weather_n_03;
                case  3: return R.drawable.weather_n_04;
                case  9: return R.drawable.weather_n_09;
                case 10: return R.drawable.weather_n_10;
                case 11: return R.drawable.weather_n_11;
                case 13: return R.drawable.weather_n_49;
                case 50: return R.drawable.weather_n_15;
            }
        }

        return R.drawable.weather_d_01;
    }

}
