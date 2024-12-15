package com.mappy.widgets.common;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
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
import java.util.Timer;
import java.util.TimerTask;

public class LogViewActivity
    extends FragmentActivity
{
    private static final String TAG = "Common.LogView";

    BufferedReader mReader;

    ListView mListView;
    ArrayAdapter<String> mAdapter;
    ArrayList<String> mLines = new ArrayList<String>();

    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.log_view);

        mListView = (ListView)findViewById(R.id.list_view);
        mAdapter = new ArrayAdapter<String>(
                this, R.layout.log_entry, R.id.log_text, mLines);
        mListView.setAdapter(mAdapter);

        OpenFile();
        AddLines();
        ScrollToBottom();

        EditText searchText = (EditText)findViewById(R.id.search_text);
        searchText.addTextChangedListener(
            new TextWatcher()
            {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after)
                {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count)
                {
                    mAdapter.getFilter().filter(s.toString());
                    ScrollToBottom();
                }

                @Override
                public void afterTextChanged(Editable s)
                {
                }
            });


        Button addDummy = findViewById(R.id.log_add_dummy);
        addDummy.setOnClickListener(v ->
            {
                FLogger.Log(TAG, "Dummy line");
                //AddLines(); << let the timer do this instead
            });

        Button scrollButton = findViewById(R.id.log_scroll_bottom);
        scrollButton.setOnClickListener(v -> ScrollToBottom());

        Timer timer = new Timer();
        timer.schedule(
            new TimerTask() {
                @Override
                public void run()
                {
                    TimerMethod();
                }
            }, 0, 1000);
    }

    void TimerMethod()
    {
        this.runOnUiThread(
            new Runnable()
            {
                public void run()
                {
                    AddLines();
                }
            });
    }

    void OpenFile()
    {
        File logFile = new File(getCacheDir(), "log.txt");
        if (logFile.exists())
        {
            try
            {
                FileInputStream inputStream = new FileInputStream(logFile);
                mReader = new BufferedReader(new InputStreamReader(inputStream));
            }
            catch(IOException e)
            {
                Log.d(TAG, "Error opening: " + e);
            }
        }
    }

    void AddLines()
    {
        try
        {
            int lastPosition = mAdapter.getCount() - 1;
            int currPosition = mListView.getSelectedItemPosition(); // TODO: always returns -1
            boolean wasAtBottom = (currPosition == lastPosition);

            String line;
            boolean gotLines = false;
            while( (line = mReader.readLine()) != null )
            {
                mLines.add(line);
                gotLines = true;
            }

            if (gotLines)
                mAdapter.notifyDataSetChanged();

            if (wasAtBottom || true)
            {
                ScrollToBottom();
            }
        }
        catch(IOException e)
        {
            Log.d(TAG, "Error adding: " + e);
        }
    }

    void ScrollToBottom()
    {
        mListView.setSelection(mAdapter.getCount() - 1);
    }
}
