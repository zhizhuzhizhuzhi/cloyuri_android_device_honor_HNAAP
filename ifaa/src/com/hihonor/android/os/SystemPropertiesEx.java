package com.hihonor.android.os;

import android.compat.annotation.UnsupportedAppUsage;
import android.os.SystemProperties;

public class SystemPropertiesEx {
    @UnsupportedAppUsage
    public SystemPropertiesEx() {}

    @UnsupportedAppUsage
    public static String get(String key) {
        return SystemProperties.get(key);
    }

    @UnsupportedAppUsage
    public static String get(String key, String def) {
        return SystemProperties.get(key, def);
    }

    @UnsupportedAppUsage
    public static boolean getBoolean(String key, boolean def) {
        return SystemProperties.getBoolean(key, def);
    }

    @UnsupportedAppUsage
    public static int getInt(String key, int def) {
        return SystemProperties.getInt(key, def);
    }

    @UnsupportedAppUsage
    public static long getLong(String key, long def) {
        return SystemProperties.getLong(key, def);
    }

    @UnsupportedAppUsage
    public static void set(String key, String val) {
        SystemProperties.set(key, val);
    }
}
