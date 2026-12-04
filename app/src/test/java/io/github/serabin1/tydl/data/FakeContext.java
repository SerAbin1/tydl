package io.github.serabin1.tydl.data;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;

public class FakeContext extends ContextWrapper {
    private final CountingSharedPreferences prefs = new CountingSharedPreferences();

    public FakeContext() {
        super(null);
    }

    @Override
    public Context getApplicationContext() {
        return this;
    }

    @Override
    public SharedPreferences getSharedPreferences(String name, int mode) {
        return prefs;
    }

    public CountingSharedPreferences getPrefs() {
        return prefs;
    }
}
