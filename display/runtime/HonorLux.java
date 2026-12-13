package org.cloyuri.honor;

import android.app.KeyguardManager;
import android.content.Context;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;
import java.lang.reflect.Method;
import java.util.Observer;
import java.util.function.BiConsumer;

/** All filter calls and brightness callbacks are serialized on the display handler. */
@SuppressWarnings("deprecation")
public final class HonorLux implements AutoCloseable {
    private static final String PREFIX = "com.android.server.display.";
    private static Object engine;
    private final Object filter;
    private final Method feed, changed, current, ack, locked, detach, power;
    private final KeyguardManager keyguard;
    private final Observer observer;
    private final BiConsumer<Float, Float> receiver;
    private boolean closed;
    private Boolean lastLocked;
    private final Context context;
    private static StockCurve curve;
    private static Object dormantFilter;
    private boolean disabled;
    private Policy policy;
    private float rawLux=-1, acceptedLux=-1;
    private void refresh() {
        if(!closed && acceptedLux>=0) receiver.accept(Float.NaN,acceptedLux);
    }
    public boolean needsHistogram(){return !closed && policy.engine==null && policy.cfg.fullSceneApl;}
    public void displayNear(float value){if(!closed)policy.displayNear(value>0);}
    public void covered(float active){ if(!closed)policy.cover(active>0); }
    public void histogram(float value){if(!closed && Float.isFinite(value))apl(Math.round(StockCurve.convert(Math.max(.01f, Math.min(1f,value)), PanelApl.apl_ratio, PanelApl.apl_multiple)));}
    public float ramp(float from,float to){return closed?0:policy.ramp(from,to);}
    public void progress(float value){if(!closed)policy.progress(value);}
    public void apl(float ratio){
        if(!closed && policy.engine==null && Float.compare(policy.ratio,ratio)!=0){
            policy.ratio=ratio;
            if(acceptedLux>policy.cfg.aplLuxThreshold)refresh();
        }
    }
    public String toString(){
        return "hour="+policy.hour+" day="+policy.filter.getDayModeEnable()+" darkIndex="+policy.darkIndex+
                " landscape="+policy.landscape+" near="+policy.near+" touch="+policy.touch+
                " sunlight="+policy.sunny+" DE="+(policy.engine!=null)+" ratio="+policy.ratio+
                " secondThreshold="+policy.threshold;
    }

    public float brightness(float lux, float adjustment, int user) {
        if (closed || disabled) return Float.NaN;
        try {
            if (curve == null) curve = new StockCurve(context);
            return policy.evaluate(curve,lux,adjustment,user);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            disabled = true;
            Log.e("HonorLux","Stock brightness unavailable",error);
            return Float.NaN;
        }
    }

    public HonorLux(Context context, Handler handler, BiConsumer<Float, Float> receiver)
            throws ReflectiveOperationException {
        this.context = context;
        this.receiver = receiver;
        keyguard = context.getSystemService(KeyguardManager.class);
        Class<?> f = Class.forName(PREFIX + "HwAmbientLuxFilterAlgo");
        filter = dormantFilter==null?f.getConstructor(int.class).newInstance(350):dormantFilter;
        dormantFilter=null;
        f.getMethod("updateFirstAmbientLuxEnable", boolean.class).invoke(filter, true);
        feed = f.getMethod("handleLightSensorEvent", long.class, float.class);
        changed = f.getMethod("needToUpdateBrightness");
        current = f.getMethod("getCurrentAmbientLux");
        ack = f.getMethod("updateNeedToUpdateBrightnessFlag");
        locked = f.getMethod("setKeyguardLockedStatus", boolean.class);
        Class<?> e = Class.forName(PREFIX + "HwDualSensorEventListenerImpl");
        if (engine == null) {
            Object instance = e.getMethod("getInstance", SensorManager.class, Context.class)
                    .invoke(null, context.getSystemService(SensorManager.class), context);
            e.getMethod("initBootCompleteValues").invoke(instance);
            engine = instance;
        }
        if ((int)e.getMethod("getModuleSensorOption", String.class)
                .invoke(engine, "HwNormalizedAutomaticBrightnessController") != 2) {
            throw new IllegalStateException("Unexpected HNAAP sensor configuration");
        }
        observer = (source, value) -> {
            if (!(value instanceof long[])) return;
            long[] event = (long[])value;
            if (event.length < 4 || event[0] < 0) return;
            float lux = event[0];
            long time = SystemClock.uptimeMillis();
            handler.post(() -> update(time, lux));
        };
        detach = e.getMethod("detachFusedSensorData", Observer.class);
        power = e.getMethod("updatePowerOnState", boolean.class);
        power.invoke(engine, true);
        try {
            policy=new Policy(context,handler,filter,this::refresh);
            e.getMethod("attachFusedSensorData", Observer.class).invoke(engine, observer);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            close();
            throw ex;
        }
    }

    private void update(long time, float lux) {
        if (closed) return;
        Float accepted = null;
        try {
            boolean state = keyguard != null && keyguard.isKeyguardLocked();
            if (lastLocked == null || state != lastLocked) {
                locked.invoke(filter, state);
                lastLocked = state;
            }
            rawLux=lux;
            policy.before(time);
            float processed=policy.processLux(lux);
            feed.invoke(filter, time, processed);
            if ((Boolean) changed.invoke(filter)) {
                accepted = ((Number)current.invoke(filter)).floatValue();
                ack.invoke(filter);
                accepted=policy.adapt(processed,accepted);
                if (!Float.isFinite(accepted) || accepted < 0) return;
                acceptedLux=accepted;
            } else if(policy.changed()) accepted=acceptedLux;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            Log.e("HonorLux", "Stock filter failed", ex);
            close();
            return;
        }
        receiver.accept(lux, accepted);
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        if(policy!=null)try{policy.close(); dormantFilter=filter;}catch(RuntimeException|LinkageError e){Log.w("HonorLux","policy cleanup",e);}
        try {
            detach.invoke(engine, observer);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            Log.e("HonorLux", "Cannot detach sensors", ex);
        }
        try {
            power.invoke(engine, false);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            Log.e("HonorLux", "Cannot clear power state", ex);
        }
    }
}
