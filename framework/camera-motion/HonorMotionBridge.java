package com.hihonor.android.hwextdevice;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;
import java.lang.ref.WeakReference;
import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** The OEM Java motion API backed by the device's original stable motion HAL. */
public final class HonorMotionBridge {
    private static final String TAG = "HonorMotionBridge";
    private static final String HAL = "vendor.honor.hardware.motion.IMotion";
    private static final String CALLBACK = "vendor.honor.hardware.motion.IMotionCallback";
    private static final String HASH = "23e142b84a03669b0e133b4e70a081427def7462";
    private static final String PREFIX = "com.hihonor.android.hwextdevice.";
    private static IBinder service;
    private static int[] supported = new int[0];
    private static ClassLoader oemLoader;
    private static boolean callbackRegistered;
    private static final AtomicLong nextQueue = new AtomicLong(1);
    private static final ConcurrentHashMap<Long, Queue> queues = new ConcurrentHashMap<>();
    private static final Object eventLock = new Object();
    private static final MotionCallback callback = new MotionCallback();

    private static final class Queue {
        final WeakReference<Object> target;
        final ConcurrentHashMap<Integer, Object> devices = new ConcurrentHashMap<>();
        Queue(Object object) { target = new WeakReference<>(object); }
    }
    private interface Writer { void write(Parcel parcel); }
    private static Parcel call(int code, Writer writer) throws Exception {
        IBinder remote = service;
        if (remote == null || !remote.isBinderAlive()) throw new RemoteException("Motion HAL unavailable");
        Parcel data = Parcel.obtain(), reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(HAL);
            if (writer != null) writer.write(data);
            if (!remote.transact(code, data, reply, 0)) throw new RemoteException("Motion HAL transaction " + code + " unsupported");
            reply.readException();
            return reply;
        } catch (Exception error) {
            reply.recycle();
            throw error;
        } finally { data.recycle(); }
    }
    private static int integerCall(int code, Writer writer) throws Exception {
        Parcel reply = call(code, writer);
        try { return reply.readInt(); } finally { reply.recycle(); }
    }
    private static void requireSuccess(String operation, int status) {
        if (status != 0) throw new IllegalStateException(operation + " failed: " + status);
    }
    public static synchronized void init(Object manager, boolean debug) {
        try {
            oemLoader = manager.getClass().getClassLoader();
            if (service != null && service.isBinderAlive()) return;
            service = (IBinder) Class.forName("android.os.ServiceManager")
                    .getDeclaredMethod("getService", String.class).invoke(null, HAL + "/default");
            if (service == null) throw new IllegalStateException("Original motion HAL not registered");
            service.linkToDeath(new IBinder.DeathRecipient() {
                @Override public void binderDied() {
                    synchronized (HonorMotionBridge.class) {
                        service = null; supported = new int[0]; callbackRegistered = false;
                        for (Queue queue : queues.values()) queue.devices.clear();
                    }
                    Log.e(TAG, "Original motion HAL died; subscriptions invalidated");
                }
            }, 0);
            Parcel version = call(16777215, null);
            try { if (version.readInt() != 1) throw new IllegalStateException("Unaudited motion HAL version"); }
            finally { version.recycle(); }
            Parcel hash = call(16777214, null);
            try { if (!HASH.equals(hash.readString())) throw new IllegalStateException("Unaudited motion HAL hash"); }
            finally { hash.recycle(); }
            requireSuccess("initMoiton", integerCall(6, null));
            Parcel capabilities = call(9, p -> p.writeInt(0));
            try {
                int result = capabilities.readInt();
                int[] values = capabilities.createIntArray();
                if (result < 0 || values == null || values.length > 1024 || result != values.length)
                    throw new IllegalStateException("Invalid original motion capability list: " + result);
                for (int value : values) if (value <= 0 || value > 65535)
                    throw new IllegalStateException("Invalid original motion type " + value);
                supported = values;
            } finally { capabilities.recycle(); }
            Log.i(TAG, "Original motion HAL initialized, capabilities=" + Arrays.toString(supported));
        } catch (Exception error) {
            service = null; supported = new int[0]; callbackRegistered = false;
            throw failure("initialize original motion HAL", error);
        }
    }
    public static synchronized int getDeviceList(Object manager) {
        try {
            Class<?> iface = Class.forName(PREFIX + "devices.IHWExtDevice", true, oemLoader);
            Class<?> motion = Class.forName(PREFIX + "devices.HWExtMotion", true, oemLoader);
            Object devices = Array.newInstance(iface, supported.length);
            for (int i = 0; i < supported.length; i++)
                Array.set(devices, i, motion.getConstructor(int.class).newInstance(supported[i] * 100));
            method(manager.getClass(), "setDeviceList", devices.getClass()).invoke(manager, devices);
            return supported.length;
        } catch (Exception error) { throw failure("publish actual motion devices", error); }
    }
    public static synchronized boolean supports(int feature) {
        for (int value : supported) if (value == feature) return true;
        return false;
    }
    public static synchronized long createQueue(Object queue, float[] originalBuffer) {
        try {
            if (!callbackRegistered) {
                // The callback crosses the stable vendor interface, like its generated AIDL stub.
                Method stability = Binder.class.getDeclaredMethod("markVintfStability");
                stability.setAccessible(true); stability.invoke(callback);
                requireSuccess("registerMotionCallback", integerCall(5, p -> p.writeStrongBinder(callback)));
                callbackRegistered = true;
            }
            long id = nextQueue.getAndIncrement();
            queues.put(id, new Queue(queue));
            return id;
        } catch (Exception error) { throw failure("register original motion callback", error); }
    }
    public static synchronized int enable(long id, Object device) {
        Queue queue = queues.get(id);
        if (queue == null || queue.target.get() == null) return -1;
        try {
            int subtype = number(device, "getHWExtDeviceSubType"), feature = subtype / 100;
            if (!supports(feature)) return -1;
            if (queue.devices.containsKey(subtype)) {
                if (number(queue.devices.get(subtype), "getHWExtDeviceAction") == number(device, "getHWExtDeviceAction")) return 2;
                Log.e(TAG, "A different configuration is active for motion " + subtype); return -1;
            }
            int packed = number(device, "getHWExtDeviceAction");
            int action = packed >> 16, delay = packed & 0xffff;
            boolean active = activeElsewhere(subtype, id);
            queue.devices.put(subtype, device);
            int status;
            try { status = active ? 0 : integerCall(7, p -> { p.writeInt(feature); p.writeInt(action); p.writeInt(delay); }); }
            catch (Exception error) { queue.devices.remove(subtype); throw error; }
            if (status != 0) { queue.devices.remove(subtype); Log.e(TAG, "startMotionReco " + feature + " returned " + status); return -1; }
            Log.i(TAG, "Motion subscription enabled: subtype=" + subtype + " action=" + action + " delay=" + delay);
            return active ? 2 : 1;
        } catch (Exception error) { Log.e(TAG, "Motion subscription failed", error); return -1; }
    }
    private static boolean activeElsewhere(int subtype, long excluded) {
        for (Map.Entry<Long, Queue> entry : queues.entrySet())
            if (entry.getKey() != excluded && entry.getValue().devices.containsKey(subtype)) return true;
        return false;
    }
    public static synchronized int disable(long id, Object device) {
        Queue queue = queues.get(id);
        if (queue == null) return -1;
        try {
            int subtype = number(device, "getHWExtDeviceSubType");
            if (!queue.devices.containsKey(subtype)) return -1;
            if (!activeElsewhere(subtype, id)) {
                int status = integerCall(8, p -> p.writeInt(subtype / 100));
                if (status != 0) { Log.e(TAG, "stopMotionReco returned " + status); return -1; }
            }
            queue.devices.remove(subtype);
            Log.i(TAG, "Motion subscription disabled: subtype=" + subtype);
            return 1;
        } catch (Exception error) { Log.e(TAG, "Motion unsubscribe failed", error); return -1; }
    }
    public static synchronized void destroyQueue(long id) {
        Queue queue = queues.get(id);
        if (queue == null) return;
        for (Object device : new HashMap<>(queue.devices).values()) disable(id, device);
        queues.remove(id);
    }
    public static synchronized void dispose(Object manager) {
        for (long id : new HashSet<>(queues.keySet())) destroyQueue(id);
        // Do not deinitialize a system-wide HAL used by other clients.
    }
    private static int number(Object object, String name) throws Exception {
        return (Integer) method(object.getClass(), name).invoke(object);
    }
    private static Method method(Class<?> type, String name, Class<?>... args) throws Exception {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try { Method method = current.getDeclaredMethod(name, args); method.setAccessible(true); return method; }
            catch (NoSuchMethodException absent) { }
        }
        throw new NoSuchMethodException(type.getName() + "." + name);
    }
    private static IllegalStateException failure(String operation, Exception error) {
        Log.e(TAG, "Cannot " + operation, error);
        return new IllegalStateException("Cannot " + operation, error);
    }
    private static final class MotionCallback extends Binder {
        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code == IBinder.INTERFACE_TRANSACTION) { reply.writeString(CALLBACK); return true; }
            if (code == 16777215) { data.enforceInterface(CALLBACK); reply.writeNoException(); reply.writeInt(1); return true; }
            if (code == 16777214) { data.enforceInterface(CALLBACK); reply.writeNoException(); reply.writeString(HASH); return true; }
            if (code != 1) return super.onTransact(code, data, reply, flags);
            data.enforceInterface(CALLBACK);
            if (data.readInt() != 1) throw new IllegalArgumentException("Missing original motion event");
            int begin = data.dataPosition(), size = data.readInt();
            if (size < 16 || size > data.dataSize() - begin) throw new IllegalArgumentException("Invalid original motion event size");
            int feature = data.readInt(), count = data.readInt();
            int[] values = data.createIntArray();
            if (count < 0 || count > 1024 || values == null || count > values.length || data.dataPosition() > begin + size)
                throw new IllegalArgumentException("Invalid original motion event values");
            data.setDataPosition(begin + size);
            synchronized (eventLock) { dispatch(feature, count, values); }
            if (reply != null) reply.writeNoException();
            return true;
        }
    }
    private static void dispatch(int feature, int count, int[] values) {
        int subtype = feature * 100;
        float[] converted = new float[count];
        // The stock HWExtMotionService numerically converts all motion data,
        // except feature12, whose payload contains float bit patterns.
        for (int i = 0; i < count; i++) converted[i] = feature == 12 ? Float.intBitsToFloat(values[i]) : values[i];
        for (Queue queue : queues.values()) {
            Object target = queue.target.get(), device = queue.devices.get(subtype);
            if (target == null || device == null) continue;
            try {
                Class<?> eventClass = Class.forName(PREFIX + "HWExtDeviceEvent", true, oemLoader);
                Object event = eventClass.getConstructor().newInstance();
                method(eventClass, "setDeviceType", int.class).invoke(event, 1);
                method(eventClass, "setSubDeviceType", int.class).invoke(event, subtype);
                method(eventClass, "setDeviceValues", float[].class, int.class).invoke(event, converted, count);
                method(target.getClass(), "dispatchDeviceEvent", eventClass).invoke(target, event);
                Log.i(TAG, "Original motion event dispatched: type=" + feature + " values=" + Arrays.toString(converted));
            } catch (Exception error) { Log.e(TAG, "Cannot dispatch original motion event", error); }
        }
    }
}
