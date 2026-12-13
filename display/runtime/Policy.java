package org.cloyuri.honor;

import android.content.Context;
import android.os.Handler;
import android.os.IBinder;
import android.os.PersistableBundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.hardware.*;
import android.view.Surface;
import android.hardware.display.DisplayManager;
import com.android.server.display.*;
import com.hihonor.displayengine.*;
import java.time.LocalTime;
import java.util.TreeMap;
import java.util.ArrayList;

public final class Policy implements AutoCloseable, SensorEventListener {
    final HwBrightnessXmlLoader.Data cfg = HwBrightnessXmlLoader.getData();
    final HwAmbientLuxFilterAlgo filter;
    final Context context;
    final Handler handler;
    final Runnable refresh;
    final DisplayManager display;
    final SensorManager sensors;
    final DarkAdaptDetector detector;
    static long lastOff=-1;
    final long start=SystemClock.elapsedRealtime();
    long darkSince=-1, changeAt;
    boolean landscape, requestedLandscape, near, touch, closed, first=true, manual, sunny, hdr;
    int hour=-1, darkIndex=-1, user=-1;
    float lastLux=-1, threshold=-1, ratio=Float.NaN, nightSeconds;
    IDisplayEngineService engine;
    private final Runnable clearNear=()->setNear(false);
    private final Runnable markNear=()->setNear(true);
    private final Runnable step=this::tick;
    private final IDisplayEngineCallback.Stub callback=new IDisplayEngineCallback.Stub(){
        public void onEventWithData(int code,PersistableBundle data){}
        public void onEvent(int code,int extra){
            if(code==3) handler.post(()->{
                if(closed)return;
                int value=extra&255;
                boolean nextHdr=(extra>>>8)==1;
                if(value>=100 && value<=150 && (value!=ratio||nextHdr!=hdr)){
                    ratio=value; hdr=nextHdr;
                    if(lastLux>cfg.aplLuxThreshold)refresh.run();
                }
            });
        }
    };
    Policy(Context c,Handler h,Object algo,Runnable r){
        context=c;handler=h;filter=(HwAmbientLuxFilterAlgo)algo;refresh=r;
        display=c.getSystemService(DisplayManager.class);
        sensors=c.getSystemService(SensorManager.class);
        detector=cfg.darkAdaptEnable?new DarkAdaptDetector(cfg):null;
        if(cfg.allowLabcUseProximity){
            Sensor s=sensors.getDefaultSensor(Sensor.TYPE_PROXIMITY);
            if(s!=null)sensors.registerListener(this,s,SensorManager.SENSOR_DELAY_NORMAL,h);
        }
        try{
            IBinder b=(IBinder)Class.forName("android.os.ServiceManager").getMethod("checkService",String.class).invoke(null,"DisplayEngineService");
            if(b!=null && "com.hihonor.displayengine.IDisplayEngineService".equals(b.getInterfaceDescriptor())){
                engine=IDisplayEngineService.Stub.asInterface(b);
                engine.registerCallback(callback);
            }
        }catch(Exception|LinkageError e){engine=null;Log.w("HonorLux","DisplayEngine unavailable",e);}
    }
    public static float brightnessFloat255ToFloat(float x){return x/255f;}
    public static float brightnessFloatToFloat255(float x){return x*255f;}
    public static boolean floatEquals255(float a,float b){return Math.abs(a-b)<0.0001f;}
    public void onAccuracyChanged(Sensor s,int a){}
    public void onSensorChanged(SensorEvent e){
        if(closed||e.values.length==0||!Float.isFinite(e.values[0]))return;
        boolean n=e.values[0]>=0 && e.values[0]<Math.min(5f,e.sensor.getMaximumRange());
        handler.removeCallbacks(n?clearNear:markNear);
        Runnable action=n?markNear:clearNear;
        if(n!=physicalNear&&!handler.hasCallbacks(action))
            handler.postDelayed(action,n?cfg.proximityPositiveDebounceTime:cfg.proximityNegativeDebounceTime);
    }
    private void setNear(boolean n){if(!closed){physicalNear=n;near=n||displayNear;filter.setProximityState(near);}}
    private boolean displayNear,physicalNear;
    void displayNear(boolean n){displayNear=n;setNear(physicalNear);}
    private float previous=-1, older=-1;
    float processLux(float raw){
        float value=raw;
        if(near || (touch && (cfg.touchProximityEnable || (landscape && cfg.landscapeModeUseTouchProximity))))
            value=Math.max(raw,Math.max(previous,older));
        older=previous;previous=value;
        return value;
    }
    void cover(boolean active){
        touch=active;
        filter.updateTouchProximityState(active&&(cfg.touchProximityEnable||(landscape&&cfg.landscapeModeUseTouchProximity)));
    }
    void before(long now){
        android.view.Display screen=display.getDisplay(0);
        if(screen==null)return;
        int rot=screen.getRotation();
        boolean wide=cfg.landscapeBrightnessModeEnable&&(rot==Surface.ROTATION_90||rot==Surface.ROTATION_270);
        if(wide!=requestedLandscape){
            requestedLandscape=wide;
            changeAt=now+(wide?cfg.landscapeModeEnterDelayTime:cfg.landscapeModeQuitDelayTime);
        }
        if(landscape!=wide&&now>=changeAt){
            landscape=wide;filter.updateLandscapeMode(wide);cover(touch);
        }
    }
    float adapt(float raw,float filtered){
        if(detector==null||near||touch)return filtered;
        detector.updateLux(raw,filtered);
        return detector.getDarkAdaptLux(filtered);
    }
    private void tick(){if(!closed) refresh.run();}
    private boolean sun(){return Settings.Global.getInt(context.getContentResolver(),"screen_sunlight_mode",0)==1;}
    boolean changed(){return lastLux>=0 && (hour!=LocalTime.now().getHour()||sunny!=sun());}
    float evaluate(StockCurve curve,float lux,float adjustment,int uid) throws ReflectiveOperationException {
        long now=SystemClock.elapsedRealtime();
        int h=LocalTime.now().getHour();
        if(user!=uid){darkSince=-1;manual=false;user=uid;}
        if(first||hour!=h)filter.setDayModeEnable();
        hour=h;
        if(first && cfg.nightUpModeEnable && h>=cfg.nightUpModeBeginHourTime && h<cfg.nightUpModeEndHourTime
                && lastOff>=0 && start-lastOff>=cfg.nightUpModeSwitchTimeMillis && lux<cfg.nightUpModeLuxThreshold)
            nightSeconds=cfg.nightUpModePowOnDimTime;
        sunny=sun();
        curve.sun.invoke(curve.spline,sunny);
        HwBrightnessSceneController scene=curve.scene;
        scene.mHwAmbientLuxFilterAlgo=filter;
        scene.mAmbientLux=lux;
        if(first)scene.updateSecondDarkenModeNoResponseLongEnable();
        first=false;
        lastLux=lux;
        scene.updateDarkTimeDelayFromBrightnessEnable();
        float logical=curve.evaluate(lux,adjustment,uid,filter.getDayModeEnable());
        handler.removeCallbacks(step);
        boolean night=h<cfg.dayModeBeginTime||h>=cfg.dayModeEndTime;
        if(!Float.isNaN(adjustment))manual=true;
        if(lux>1||!night){darkSince=-1;darkIndex=-1;manual=false;}
        if(cfg.darkAdaptationEnable && !manual && night && lux<=1 && !near && !touch
                && cfg.darkAdaptationTable!=null&&!cfg.darkAdaptationTable.isEmpty()){
            if(darkSince<0)darkSince=now;
            int end=Math.min(cfg.darkDefaultBrightnessIndex,cfg.darkAdaptationTable.size()-1);
            darkIndex=Math.min(end,(int)((now-darkSince)/60000));
            if(darkIndex>=0)logical=cfg.darkAdaptationTable.get(darkIndex);
            if(darkIndex<end)handler.postDelayed(step,60000-(now-darkSince)%60000);
        }
        if(lux<=cfg.aplLuxThreshold && engine==null)ratio=Float.NaN;
        if(cfg.fullSceneApl && lux>cfg.aplLuxThreshold && !hdr && Float.isFinite(ratio)
                && logical*1.2f>=(Float)curve.base.invoke(curve.spline)/255f){
            TreeMap<Integer,ArrayList<Float>> map=sunny?cfg.luxAplPlusMap:cfg.luxAplMap;
            int i=scene.getAplIndex(ratio);
            if(map!=null&&!map.isEmpty()&&i>=0&&i<cfg.aplIndexTable.length){
                float value=scene.interpolateFullScreenAplbrightness(Math.round(lux),i,map,logical);
                if(value>logical&&value<=1)logical=value;
            }
        }
        return StockCurve.convert(logical,Hd217.LEVEL,Hd217.BR);
    }
    float ramp(float current,float target){
        float a=StockCurve.convert(current,Hd217.BR,Hd217.LEVEL)*10000;
        float b=StockCurve.convert(target,Hd217.BR,Hd217.LEVEL)*10000;
        threshold=cfg.secondDarkenEnable && a-b>cfg.secondDarkenAmountTh && b<cfg.secondDarkenTargetTh
            ? StockCurve.convert((a-.8f*(a-b))/10000,Hd217.LEVEL,Hd217.BR):-1;
        float seconds=nightSeconds;nightSeconds=0;
        return seconds;
    }
    void progress(float value){
        if(value>0 && value<threshold){threshold=-1;filter.setSecondDarkenEnable(true);}
    }
    public void close(){
        closed=true;lastOff=SystemClock.elapsedRealtime();
        handler.removeCallbacks(step);handler.removeCallbacks(markNear);handler.removeCallbacks(clearNear);
        sensors.unregisterListener(this);
        if(detector!=null)detector.setAutoModeOff();
        if(engine!=null)try{engine.unregisterCallback(callback);}catch(Exception|LinkageError ignored){}
        filter.setProximityState(false);
        filter.updateTouchProximityState(false);
        filter.updateLandscapeMode(false);
        filter.setSecondDarkenEnable(false);
        filter.clear();
    }
}
