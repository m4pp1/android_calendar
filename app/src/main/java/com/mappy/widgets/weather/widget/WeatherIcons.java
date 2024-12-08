package com.mappy.widgets.weather.widget;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Dictionary;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Objects;

public class WeatherIcons
{
    private static final String TAG = "WeatherIcons";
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
    };

    public interface Callback
    {
        void Completed(HashMap<Key, Condition> conditions);
    };
    Callback mCallback;

    public WeatherIcons(Context context, Callback callback)
    {
        mCallback = callback;
        DownloadWeatherIcons(context);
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

    void DownloadWeatherIcons(Context context)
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
            HashMap<String, Bitmap> bitmapCache = new HashMap<String, Bitmap>();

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

                                // Write to dictionary
                                // TODO: there is a lot of duplication, we could save memory by reusing these
                                // even with quite a clumsy dictionary in this class
                                Key outKey = new Key();
                                outKey.mCode = Integer.valueOf(key);
                                outKey.mNight = (todKey == "night");

                                Condition condition = new Condition();
                                condition.mText = description;
                                condition.mFilename = imageFilename;

                                if (ok)
                                {
                                    Bitmap bitmap = null;

                                    if (bitmapCache.containsKey(imageFilename))
                                    {
                                        bitmap = bitmapCache.get(imageFilename);
                                    }
                                    else
                                    {
                                        String pathedFilename = context.getCacheDir() + "/" + condition.mFilename;
                                        Bitmap unprocessedBitmap = BitmapFactory.decodeFile(pathedFilename);

                                        // cropping
                                        int input_size = 100; // image dimension
                                        int valid_size = 66;  // used area at the centre of that image
                                        int offset = (input_size - valid_size) / 2;
                                        bitmap = Bitmap.createBitmap(unprocessedBitmap, offset, offset, valid_size, valid_size);

                                        bitmapCache.put(imageFilename, bitmap);
                                    }

                                    condition.mBitmap = bitmap;
                                }

                                conditions.put(outKey, condition);
                            }
                        }
                    }
                }
            }

            int numCond = conditions.size();
            int numBitmaps = bitmapCache.size();
            Log.d(TAG, "numBitmaps=" + Integer.toString(numBitmaps) + " numCond=" + Integer.toString(numCond));
        }
        catch(JSONException e)
        {
            Log.d(TAG, "oof: " + e);
        }

        mCallback.Completed(conditions);
    }
}
