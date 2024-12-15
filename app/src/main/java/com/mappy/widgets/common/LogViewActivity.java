package com.mappy.widgets.common;

import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.ListView;

import androidx.fragment.app.FragmentActivity;

import com.mappy.widgets.R;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

public class LogViewActivity
    extends FragmentActivity
{
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.log_view);

        ListView listView = (ListView)findViewById(R.id.list_view);
        String[] lines = loadLines();
        ArrayAdapter<String> arrayAdapter = new ArrayAdapter<String>(
                this, R.layout.log_entry, R.id.log_text, lines);
        listView.setAdapter(arrayAdapter);
        listView.setSelection(arrayAdapter.getCount() - 1);
    }

    String[] loadLines()
    {
        List<String> lines = new ArrayList<String>();

        File logFile = new File(getCacheDir(), "log.txt");
        if (logFile.exists())
        {
            try
            {
                FileInputStream inputStream = new FileInputStream(logFile);
                BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream));
                String line;
                while( (line = reader.readLine()) != null )
                {
                    lines.add(line);
                }
            }
            catch(IOException e)
            {
                lines.add("Error reading: " + e);
            }
        }

        return lines.toArray(new String[0]);
    }
}
