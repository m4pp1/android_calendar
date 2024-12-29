package com.mappy.widgets.weather.widget;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.AsyncTask;
import android.util.Log;

import androidx.annotation.IdRes;

import com.mappy.widgets.R;
import com.mappy.widgets.weather.forecast.Record;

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
import java.util.Map;
import java.util.Objects;

public class WeatherIcons extends AsyncTask<Void, Void, HashMap<WeatherIcons.Key, WeatherIcons.Condition>>
{
    private static final String TAG = "Weather.Icons";
    private static final boolean Debug = false;

    static public class Key
    {
        public int     mCode;
        public boolean mNight;

        public Key(int code, boolean night)
        {
            mCode = code;
            mNight = night;
        }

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
        public int mResource;
    };

    public interface Callback
    {
        void Completed(HashMap<Key, Condition> conditions);
    };

    Context mContext;
    boolean mUseSVG;
    Callback mCallback;

    public WeatherIcons(Context context, boolean useSVG, Callback callback)
    {
        mContext = context;
        mCallback = callback;
        mUseSVG = useSVG;
    }

    @Override
    protected HashMap<WeatherIcons.Key, WeatherIcons.Condition> doInBackground(Void... voids)
    {
        long start = System.currentTimeMillis();

        HashMap<Key, Condition> conditions = null;
        if (mUseSVG)
            conditions = SVG.DownloadWeatherIcons();
        else
            conditions = Descriptions.DownloadWeatherIcons(mContext);

        long time = System.currentTimeMillis() - start;
        Log.d(TAG, "Downloaded icons in " + Long.toString(time) + "ms");

        return conditions;
    }

    @Override
    public void onPostExecute(HashMap<WeatherIcons.Key, WeatherIcons.Condition> conditions)
    {
        mCallback.Completed(conditions);
    }

    //
    // Descriptions version
    //

    static class Descriptions
    {
        // Direct download link to
        // https://gist.githubusercontent.com/stellasphere/9490c195ed2b53c707087c8c2db4ec0c/
        static String UrlPath = "https://gist.githubusercontent.com/stellasphere/9490c195ed2b53c707087c8c2db4ec0c/raw/76b0cb0ef0bfd8a2ec988aa54e30ecd1b483495d/descriptions.json";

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

        public static HashMap<Key, Condition> DownloadWeatherIcons(Context context)
        {
            HashMap<Key, Condition> conditions = new HashMap<>();

            // Get index
            String outputFileName = GetFilenameFromPath(UrlPath);
            if (!FileExists(context, outputFileName))
            {
                DownloadFile(context, UrlPath, outputFileName);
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
                                    boolean day = (todKey == "day");
                                    Key outKey = new Key(Integer.valueOf(key), !day);

                                    Condition condition = new Condition();
                                    condition.mText = description;
                                    condition.mFilename = imageFilename;
                                    condition.mBitmap = bitmapCache.Fetch(context, imageFilename);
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

            // Build mapping table for SVG version
            if (false)
            {
                for(int wmo = 0; wmo < 99; ++wmo)
                {
                    WeatherIcons.Key key = new WeatherIcons.Key(wmo, false);
                    WeatherIcons.Condition condition = conditions.get(key);
                    if (condition != null)
                    {
                        int imageIndex = Integer.valueOf(condition.mFilename.substring(0,2));
                        String vagueText = "";
                        switch(imageIndex)
                        {
                            case 1: vagueText = "Clear"; break;
                            case 2: vagueText = "PartlyCloudy"; break;
                            case 3: vagueText = "FullyCloud"; break;
                            case 9: vagueText = "Showers"; break;
                            case 10: vagueText = "Rain"; break;
                            case 11: vagueText = "Thunder"; break;
                            case 13: vagueText = "Frost"; break;
                            case 50: vagueText = "Fog"; break;
                        }

                        Log.d("", "map.put(" + Integer.toString(wmo) + ", Icon." + vagueText + "); // " + condition.mText);
                    }
                }
            }

            return conditions;
        }
    }

    //
    // SVG
    //
    // TODO: Attribution and probably rework to remove descriptions.json lookup altogether
    //
    // mappings from filenames observed in descriptions.json
    // to cc0 icons from https://github.com/amedia/meteo-icons
    // performed by hand
    //

    static class SVG
    {
        enum Icon
        {
            Clear,
            PartlyCloudy,
            FullyCloud,
            Showers,
            Rain,
            Thunder,
            Frost,
            Fog,
        };

        static int mDayIcons[] =
        {
            R.drawable.weather_d_01, // Clear
            R.drawable.weather_d_03, // PartlyCloudy
            R.drawable.weather_d_04, // FullyCloud
            R.drawable.weather_d_09, // drizzle
            R.drawable.weather_d_10, // Showers
            R.drawable.weather_d_11, // Rain
            R.drawable.weather_d_49, // Frost
            R.drawable.weather_d_15, // Fog
        };

        static int mNightIcons[] =
        {
            R.drawable.weather_n_01, // Clear
            R.drawable.weather_n_03, // PartlyCloudy
            R.drawable.weather_n_04, // FullyCloud
            R.drawable.weather_n_09, // drizzle
            R.drawable.weather_n_10, // Showers
            R.drawable.weather_n_11, // Rain
            R.drawable.weather_n_49, // Frost
            R.drawable.weather_n_15, // Fog
        };

        public static HashMap<Key, Condition> DownloadWeatherIcons()
        {
            HashMap<Key, Condition> conditions = new HashMap<>();
            HashMap<Integer, Icon> map = BuildHashMap();

            for(Map.Entry<Integer, Icon> entry : map.entrySet())
            {
                int code = entry.getKey();
                Icon icon = entry.getValue();

                Condition nightCondition = new Condition();
                nightCondition.mResource = mNightIcons[icon.ordinal()];

                Condition dayCondition = new Condition();
                dayCondition.mResource = mDayIcons[icon.ordinal()];

                conditions.put(new Key(code, false), dayCondition);
                conditions.put(new Key(code, true ), nightCondition);
            }

            return conditions;
        };

        // See "Build mapping table for SVG version" above
        static HashMap<Integer, Icon> BuildHashMap()
        {
            HashMap<Integer, Icon> map = new HashMap<Integer, Icon>();

            map.put(0, Icon.Clear); // Sunny
            map.put(1, Icon.Clear); // Mainly Sunny
            map.put(2, Icon.PartlyCloudy); // Partly Cloudy
            map.put(3, Icon.FullyCloud); // Cloudy
            map.put(45, Icon.Fog); // Foggy
            map.put(48, Icon.Fog); // Rime Fog
            map.put(51, Icon.Showers); // Light Drizzle
            map.put(53, Icon.Showers); // Drizzle
            map.put(55, Icon.Showers); // Heavy Drizzle
            map.put(56, Icon.Showers); // Light Freezing Drizzle
            map.put(57, Icon.Showers); // Freezing Drizzle
            map.put(61, Icon.Rain); // Light Rain
            map.put(63, Icon.Rain); // Rain
            map.put(65, Icon.Rain); // Heavy Rain
            map.put(66, Icon.Rain); // Light Freezing Rain
            map.put(67, Icon.Rain); // Freezing Rain
            map.put(71, Icon.Frost); // Light Snow
            map.put(73, Icon.Frost); // Snow
            map.put(75, Icon.Frost); // Heavy Snow
            map.put(77, Icon.Frost); // Snow Grains
            map.put(80, Icon.Showers); // Light Showers
            map.put(81, Icon.Showers); // Showers
            map.put(82, Icon.Showers); // Heavy Showers
            map.put(85, Icon.Frost); // Light Snow Showers
            map.put(86, Icon.Frost); // Snow Showers
            map.put(95, Icon.Thunder); // Thunderstorm
            map.put(96, Icon.Thunder); // Light Thunderstorms With Hail

            return map;
        }
    }
}
