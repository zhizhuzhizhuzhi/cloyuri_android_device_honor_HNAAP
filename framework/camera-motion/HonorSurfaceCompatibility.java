package com.hihonor.android.hwextdevice;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.SurfaceView;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;

/** Observe real BLAST acquisition without intercepting its synchronization transaction. */
public final class HonorSurfaceCompatibility {
    private static final String TAG = "HonorSurfaceCompatibility";
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Map<Object, Registration> registrations = new WeakHashMap<>();
    public static synchronized void cancel(Object owner) {
        Registration old = registrations.remove(owner);
        if (old != null) { old.cancelled = true; main.removeCallbacks(old); }
    }
    public static synchronized void register(Object owner, SurfaceView view, Object callback) {
        cancel(owner);
        if (view == null || callback == null) return;
        Registration registration = new Registration(owner, view, callback);
        registrations.put(owner, registration);
        main.post(registration);
    }
    private static final class Registration implements Runnable {
        final WeakReference<Object> owner, callback;
        final WeakReference<SurfaceView> view;
        final long deadline = SystemClock.uptimeMillis() + 30000;
        volatile boolean cancelled;
        Registration(Object owner, SurfaceView view, Object callback) {
            this.owner = new WeakReference<>(owner);
            this.view = new WeakReference<>(view);
            this.callback = new WeakReference<>(callback);
        }
        private void finish() {
            Object key = owner.get();
            synchronized (HonorSurfaceCompatibility.class) {
                if (key != null && registrations.get(key) == this) registrations.remove(key);
            }
        }
        @Override public void run() {
            SurfaceView surfaceView = view.get();
            Object target = callback.get();
            if (cancelled || owner.get() == null || surfaceView == null || target == null) { finish(); return; }
            try {
                Field lockField = SurfaceView.class.getDeclaredField("mSurfaceControlLock");
                Field queueField = SurfaceView.class.getDeclaredField("mBlastBufferQueue");
                lockField.setAccessible(true); queueField.setAccessible(true);
                long frame = 0;
                synchronized (lockField.get(surfaceView)) {
                    Object queue = queueField.get(surfaceView);
                    if (queue != null) frame = (Long) queue.getClass().getMethod("getLastAcquiredFrameNum").invoke(queue);
                }
                if (frame >= 1) {
                    finish();
                    if (cancelled) return;
                    Method complete = target.getClass().getDeclaredMethod("onComplete");
                    complete.setAccessible(true); complete.invoke(target);
                    Log.i(TAG, "Original camera frame callback delivered after real BLAST buffer " + frame);
                    return;
                }
                if (SystemClock.uptimeMillis() < deadline) main.postDelayed(this, 16);
                else { finish(); Log.e(TAG, "No real BLAST buffer acquired; no frame callback was fabricated"); }
            } catch (Exception error) { finish(); Log.e(TAG, "Cannot observe original camera BLAST queue", error); }
        }
    }
}
