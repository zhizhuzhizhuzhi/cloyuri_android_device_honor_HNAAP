package com.hihonor.android.app;

import android.compat.annotation.UnsupportedAppUsage;
import android.content.Context;

import android.util.Log;

import org.json.JSONObject;

/** Optional OEM statistics reporting; independent of payment authentication. */
public final class HiViewEx {
    private static final String TAG = "HiViewEx";

    private HiViewEx() {}

    @UnsupportedAppUsage
    public static HiEventEx byContent(int eventId, Context context, String content) {
        return new HiEventEx(eventId).putAppInfo(context);
    }

    @UnsupportedAppUsage
    public static HiEventEx byJson(int eventId, JSONObject json) {
        return new HiEventEx(eventId);
    }

    @UnsupportedAppUsage
    public static void report(HiEventEx event) {
        // Match the stock missing-SDK path. Keep only the event identifier in
        // local diagnostics; do not log application metadata or payment data.
        if (event != null) {
            Log.i(TAG, "HiView SDK unavailable; event=" + event.eventId());
        }
    }
}
