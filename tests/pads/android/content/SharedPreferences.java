// SPDX-License-Identifier: GPL-3.0-or-later
package android.content;

import java.util.HashMap;
import java.util.Map;

public class SharedPreferences {
    private final Map<String, String> data = new HashMap<>();

    public String getString(String key, String fallback) { return data.getOrDefault(key, fallback); }
    public Editor edit() { return new Editor(); }

    public class Editor {
        private final Map<String, String> pending = new HashMap<>();

        public Editor putString(String key, String value) { pending.put(key, value); return this; }
        public Editor remove(String key) { return putString(key, null); }
        public boolean commit() {
            pending.forEach((key, value) -> {
                if (value == null) data.remove(key);
                else data.put(key, value);
            });
            return true;
        }
    }
}
