package io.github.serabin1.tydl.data;

import android.content.SharedPreferences;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public final class CountingSharedPreferences implements SharedPreferences {
    public int applyCount = 0;
    public int commitCount = 0;
    public int removeCount = 0;
    public int clearCount = 0;
    private final Map<String, Object> map = new HashMap<>();

    @Override public Map<String, ?> getAll() { return new HashMap<>(map); }
    @Override public String getString(String key, String defValue) {
        Object v = map.get(key);
        return v instanceof String ? (String) v : defValue;
    }
    @Override public Set<String> getStringSet(String key, Set<String> defValues) {
        Object v = map.get(key);
        return v instanceof Set ? (Set<String>) v : defValues;
    }
    @Override public int getInt(String key, int defValue) {
        Object v = map.get(key);
        return v instanceof Integer ? (Integer) v : defValue;
    }
    @Override public long getLong(String key, long defValue) {
        Object v = map.get(key);
        return v instanceof Long ? (Long) v : defValue;
    }
    @Override public float getFloat(String key, float defValue) {
        Object v = map.get(key);
        return v instanceof Float ? (Float) v : defValue;
    }
    @Override public boolean getBoolean(String key, boolean defValue) {
        Object v = map.get(key);
        return v instanceof Boolean ? (Boolean) v : defValue;
    }
    @Override public boolean contains(String key) { return map.containsKey(key); }
    @Override public Editor edit() { return new CountingEditor(); }
    @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
    @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}

    private final class CountingEditor implements Editor {
        private final Map<String, Object> pending = new HashMap<>();
        private boolean cleared = false;
        @Override public Editor putString(String key, String value) { pending.put(key, value); return this; }
        @Override public Editor putStringSet(String key, Set<String> values) { pending.put(key, values); return this; }
        @Override public Editor putInt(String key, int value) { pending.put(key, value); return this; }
        @Override public Editor putLong(String key, long value) { pending.put(key, value); return this; }
        @Override public Editor putFloat(String key, float value) { pending.put(key, value); return this; }
        @Override public Editor putBoolean(String key, boolean value) { pending.put(key, value); return this; }
        @Override public Editor remove(String key) { removeCount++; pending.put(key, null); return this; }
        @Override public Editor clear() { cleared = true; clearCount++; pending.clear(); return this; }
        @Override public boolean commit() { commitCount++; applyPending(); return true; }
        @Override public void apply() { applyCount++; applyPending(); }
        private void applyPending() {
            if (cleared) { map.clear(); cleared = false; }
            for (Map.Entry<String, Object> e : pending.entrySet()) {
                if (e.getValue() == null) map.remove(e.getKey());
                else map.put(e.getKey(), e.getValue());
            }
            pending.clear();
        }
    }
}
