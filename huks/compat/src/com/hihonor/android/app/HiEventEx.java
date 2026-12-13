package com.hihonor.android.app;

import android.compat.annotation.UnsupportedAppUsage;

import android.content.Context;

/**
 * Compatibility surface for OEM clients of the optional HiView statistics SDK.
 * This ROM does not ship that SDK. Like the stock wrapper without its backend,
 * collecting application metadata is optional and must not interrupt callers.
 * No payment command, biometric data, or authentication result is handled here.
 */
public final class HiEventEx {
    private final int eventId;

    @UnsupportedAppUsage
    public HiEventEx(int id) {
        eventId = id;
    }

    @UnsupportedAppUsage
    public HiEventEx putAppInfo(Context context) {
        // Stock returns this without collecting metadata when HiView is absent.
        return this;
    }

    @UnsupportedAppUsage
    public HiEventEx putString(String key, String value) {
        return this;
    }

    @UnsupportedAppUsage
    public HiEventEx putInt(String key, int value) {
        return this;
    }

    int eventId() {
        return eventId;
    }
}
