package org.cloyuri.honor;

import android.content.Context;
import java.lang.reflect.Method;

/** Preserve the native HD217 logical level. DisplayDeviceConfig supplies raw panel conversion. */
final class StockCurve {
    final Object spline;
    final Method sun,base;
    final com.android.server.display.HwBrightnessSceneController scene;
    private final Method interpolate;
    private final Method adjust, day, changeUser;
    private int user = 0;

    StockCurve(Context context) throws ReflectiveOperationException {
        Class<?> c = Class.forName("android.util.HwNormalizedSpline");
        spline = c.getMethod("createHwNormalizedSpline", Context.class,
                int.class, int.class, int.class).invoke(null, context, 0, 0, 0);
        interpolate = c.getMethod("interpolate",float.class);
        Method checkBase = c.getMethod("getDefaultBrightness", float.class);
        for (float[] p : new float[][]{{0,4.4f},{100,31},{5000,226},{80000,234}}) {
            float got = (Float)checkBase.invoke(spline,p[0]);
            if (!(Math.abs(got-p[1]) < .001f)) throw new IllegalStateException("Wrong HD217 curve "+got);
        }
        sun=c.getMethod("setScreenSunlightEnable",boolean.class);
        base=c.getMethod("getCurrentDefaultBrightnessNoOffset");
        scene=(com.android.server.display.HwBrightnessSceneController)Class.forName("com.android.server.display.HwBrightnessSceneController")
                .getConstructor(c).newInstance(spline);
        adjust = c.getMethod("updateLevelWithLux", float.class, float.class);
        day = c.getMethod("setDayModeEnable", boolean.class);
        changeUser = c.getMethod("updateCurrentUserId", int.class);
    }
    static float convert(float x,float[] from,float[] to) {
        if (!Float.isFinite(x) || x<0 || x>1) throw new IllegalArgumentException("brightness "+x);
        int i=1;
        while (i<from.length-1 && x>from[i]) i++;
        return to[i-1]+(to[i]-to[i-1])*((x-from[i-1])/(from[i]-from[i-1]));
    }
    float evaluate(float lux, float adjustment, int uid, boolean daytime) throws ReflectiveOperationException {
        if (user!=uid) {
            changeUser.invoke(spline,uid);
            user=uid;
        }
        day.invoke(spline,daytime);
        if (!Float.isNaN(adjustment)) {
            float level=convert(adjustment,Hd217.BR,Hd217.LEVEL)*255f;
            adjust.invoke(spline,Math.max(4f,level),lux);
        }
        float logical=(Float)interpolate.invoke(spline,lux);
        if (!(logical>0)) throw new IllegalStateException("invalid stock brightness");
        return logical;
    }
}
