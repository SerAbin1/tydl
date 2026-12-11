package io.github.serabin1.tydl.data;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;

public class FakeContext extends ContextWrapper {
    // Real Android keeps a separate file per prefs name; mirror that so stores
    // under test (daily stats, settings, guard) cannot leak into each other.
    private final java.util.Map<String, CountingSharedPreferences> byName = new java.util.HashMap<>();

    public FakeContext() {
        super(null);
    }

    @Override
    public Context getApplicationContext() {
        return this;
    }

    @Override
    public SharedPreferences getSharedPreferences(String name, int mode) {
        return getPrefs(name);
    }

    /** The daily-stats prefs, kept for existing tests that count its writes. */
    public CountingSharedPreferences getPrefs() {
        return getPrefs("tydl_daily_stats");
    }

    public CountingSharedPreferences getPrefs(String name) {
        return byName.computeIfAbsent(name, n -> new CountingSharedPreferences());
    }
}
