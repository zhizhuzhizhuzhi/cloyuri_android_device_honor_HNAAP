package com.hihonor.android.app;
import android.app.ActivityManager;
import android.os.RemoteException;
import java.util.List;
public final class ActivityManagerEx {
    private ActivityManagerEx() {}
    // AOSP has no OEM gesture-animation notifier. Match the existing camera capability
    // guard without claiming that an OEM callback was registered.
    public static void registerHwActivityNotifier(IHwActivityNotifierEx notifier, String reason) {
        if (notifier == null) return;
        if (!"gestureAnim".equals(reason)) {
            throw new UnsupportedOperationException("OEM activity notifier unavailable: " + reason);
        }
        android.util.Log.i("HonorActivityCompatibility",
                "OEM gestureAnim notification unavailable; platform window transitions remain active");
    }

    public static void unregisterHwActivityNotifier(IHwActivityNotifierEx notifier) {
        // No OEM gesture callback is registered on this platform.
    }
    public static void setThreadScheduler(int tid, int policy, int priority) {
        try {
            android.os.Process.setThreadScheduler(tid, policy, priority);
        } catch (IllegalArgumentException | SecurityException unavailable) {
            // Scheduling is a performance hint, not a prerequisite for opening the camera.
            android.util.Log.w("HonorActivityCompatibility",
                    "Thread scheduler request rejected; retaining current scheduling", unavailable);
        }
    }
    public static int getCurrentUser() { return ActivityManager.getCurrentUser(); }
    public static void registerUserSwitchObserver(UserSwitchObserverEx observer, String name)
            throws RemoteException {
        ActivityManager.getService().registerUserSwitchObserver(observer.observer, name);
    }
    public static ActivityManager.RunningAppProcessInfo getAppRunningProcessByPid(int pid)
            throws RemoteException {
        List<ActivityManager.RunningAppProcessInfo> processes =
                ActivityManager.getService().getRunningAppProcesses();
        if (processes != null) {
            for (ActivityManager.RunningAppProcessInfo process : processes) {
                if (process.pid == pid) return process;
            }
        }
        return null;
    }
}
