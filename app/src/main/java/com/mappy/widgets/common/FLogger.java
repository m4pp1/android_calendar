package com.mappy.widgets.common;

import android.content.Context;
import android.util.Log;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.Calendar;

public class FLogger
{
    /*static class Instance
    {
        File mFile;
        BufferedWriter mWriter;

        Instance()
        {
            mFile = new File("log.txt");
            try
            {
                mWriter = new BufferedWriter(new FileWriter(mFile, true));
            }
            catch(IOException e)
            {
                e.printStackTrace();
            }
        }

        void Log(String text)
        {
            if (mWriter != null)
            {
                try
                {
                    mWriter.append(text);
                    mWriter.flush();
                }
                catch(IOException e)
                {
                    e.printStackTrace();
                }
            }

            Log.d("LOGGER", text);
        }
    };

    static Instance mInstance;

    static void Log(String text)
    {
        if (mInstance == null)
            mInstance = new Instance();

        mInstance.Log(text);
    }*/

    static File mCacheDir;

    public static void Init(Context context)
    {
        if (mCacheDir == null)
        {
            mCacheDir = context.getCacheDir();
            Log("LOGGER", "Starting session");
        }
    }

    public static void Log(String tag, String text)
    {
        if (mCacheDir != null)
        {
            Calendar calendarNow = Calendar.getInstance();
            String line = calendarNow.getTime().toString() + " " + tag + ": " + text;

            File logFile = new File(mCacheDir, "log.txt");
            try
            {
                if (!logFile.exists())
                {
                    logFile.createNewFile();
                }

                //BufferedWriter for performance, true to set append to file flag
                BufferedWriter buf = new BufferedWriter(new FileWriter(logFile, true));
                buf.append(line);
                buf.newLine();
                buf.close();
            }
            catch (IOException e)
            {
                e.printStackTrace();
            }
        }

        Log.d(tag, text);
    }
}
