package org.cloyuri.honor.motion;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import android.util.Log;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** HNAAP only. Subscribe while SystemUI is bound. No raw samples leave this process. */
public final class MotionService extends Service {
    private static final String TAG = "HonorPocket";
    private static final String API = "com.hihonor.android.hwextdevice.";
    private final HandlerThread thread = new HandlerThread(TAG);
    private Handler worker;
    private Messenger client;
    private Object manager, listener, pocket, pickup;
    private Method unregister;
    private int covered = -1;

    @Override public void onCreate() {
        super.onCreate();
        thread.start();
        worker = new Handler(thread.getLooper());
    }
    @Override public IBinder onBind(Intent intent) {
        return new Messenger(new Handler(worker.getLooper(), msg -> {
            if (msg.what != 1 || msg.replyTo == null) return true;
            client = msg.replyTo;
            if (listener == null) startSensors();
            if (covered >= 0) send(19, covered);
            return true;
        })).getBinder();
    }
    private void send(int type, int value) {
        if (client == null) return;
        try { client.send(Message.obtain(null, type, value, 0)); }
        catch (RemoteException e) { client = null; }
    }
    private void event(Object e) {
        if (e == null || listener == null) return;
        try {
            Class<?> c = e.getClass();
            int type = (int)c.getMethod("getSubDeviceType").invoke(e);
            float[] data = (float[])c.getMethod("getDeviceValues").invoke(e);
            if (data == null) return;
            if (type == 1900 && data.length >= 2 && Float.isFinite(data[1])
                    && (int)c.getMethod("getDeviceValuesLen").invoke(e) >= 2) {
                covered = data[1] < 1f ? 1 : 0;
                send(19, covered);
            } else if (type == 100) {
                send(1, 0);
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            Log.w(TAG, "Invalid motion event", ex);
        }
    }
    private void startSensors() {
        try {
            Class<?> m = Class.forName(API + "HWExtDeviceManager");
            Class<?> l = Class.forName(API + "HWExtDeviceEventListener");
            Class<?> d = Class.forName(API + "devices.IHWExtDevice");
            Class<?> motion = Class.forName(API + "devices.HWExtMotion");
            manager = m.getMethod("getInstance", android.content.Context.class).invoke(null, this);
            unregister = m.getMethod("unregisterDeviceListener", l, d);
            Method register = m.getMethod("registerDeviceListener", l, d, Handler.class);
            pocket = motion.getConstructor(int.class, int.class, int.class, int.class)
                    .newInstance(1900, -1, 0, 1);
            pickup = motion.getConstructor(int.class).newInstance(100);
            listener = Proxy.newProxyInstance(l.getClassLoader(), new Class<?>[]{l}, (p, f, a) -> {
                switch (f.getName()) {
                    case "hashCode": return System.identityHashCode(p);
                    case "equals": return p == a[0];
                    case "toString": return TAG;
                    case "onDeviceDataChanged": event(a[0]); break;
                }
                return null;
            });
            boolean ok = (boolean)register.invoke(manager, listener, pocket, worker);
            boolean lift = (boolean)register.invoke(manager, listener, pickup, worker);
            Log.i(TAG, "headDownAls=" + ok + " pickup=" + lift);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Log.w(TAG, "Motion unavailable", e);
            stopSensors();
        }
    }
    private void stopSensors() {
        if (listener != null) {
            for (Object device : new Object[]{pickup, pocket}) {
                try { unregister.invoke(manager, listener, device); }
                catch (ReflectiveOperationException | RuntimeException e) {
                    Log.w(TAG, "Unregister failed", e);
                }
            }
        }
        listener = null;
        covered = -1;
    }
    @Override public void onDestroy() {
        worker.post(() -> { client = null; stopSensors(); thread.quitSafely(); });
        super.onDestroy();
    }
}
