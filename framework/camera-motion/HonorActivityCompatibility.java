package com.hihonor.android.hwextdevice;

import android.os.Build;
import android.os.IBinder;
import android.os.IInterface;
import android.util.Log;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** Capability guard for an optional OEM-only gesture-animation notification. */
public final class HonorActivityCompatibility {
    private static final Set<IBinder> unavailableGestureNotifiers =
            Collections.newSetFromMap(new WeakHashMap<IBinder, Boolean>());
    private static boolean lacksOemExtension() {
        try {
            Class.forName("android.app.IActivityTaskManager").getMethod("getHwInnerService");
            return false;
        } catch (ClassNotFoundException | NoSuchMethodException absent) { return true; }
    }
    public static synchronized boolean unavailableRegistration(Object notifier, String reason) {
        if (!"HNAAP".equals(Build.DEVICE) || !"gestureAnim".equals(reason)
                || !(notifier instanceof IInterface) || !lacksOemExtension()) return false;
        unavailableGestureNotifiers.add(((IInterface) notifier).asBinder());
        Log.i("HonorActivityCompatibility", "OEM gestureAnim notification unavailable; platform window transitions remain active");
        return true;
    }
    public static synchronized boolean unavailableUnregistration(Object notifier) {
        return notifier instanceof IInterface
                && unavailableGestureNotifiers.contains(((IInterface) notifier).asBinder());
    }
}
