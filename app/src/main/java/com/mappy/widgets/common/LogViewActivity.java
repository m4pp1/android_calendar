package com.mappy.widgets.common;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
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

public class LogViewActivity
    extends FragmentActivity
{
    ListView mListView;
    ArrayAdapter<String> mAdapter;

    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.log_view);

        mListView = (ListView)findViewById(R.id.list_view);
        String[] lines = LoadLines();
        mAdapter = new ArrayAdapter<String>(
                this, R.layout.log_entry, R.id.log_text, lines);
        mListView.setAdapter(mAdapter);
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

        Button button = findViewById(R.id.log_scroll_bottom);
        button.setOnClickListener(
            new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    ScrollToBottom();
                }
            });
    }

    String[] LoadLines()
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

    void ScrollToBottom()
    {
        mListView.setSelection(mAdapter.getCount() - 1);
    }
}
