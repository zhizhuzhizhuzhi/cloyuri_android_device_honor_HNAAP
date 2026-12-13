package org.ifaa.android.manager;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.hardware.fingerprint.Fingerprint;
import android.hardware.fingerprint.FingerprintManager;
import android.os.IBinder;
import android.os.RemoteException;
import android.os.SystemProperties;
import android.provider.Settings;
import android.util.Log;

import org.ifaa.android.manager.internal.IHwIFAAService;
import org.ifaa.android.manager.internal.IHwIFAAServiceCallBack;

import org.json.JSONObject;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class IFAAManagerV4Impl extends IFAAManagerV4 {
    private static final String TAG = "HonorIFAAManager";
    private static final String SERVICE_PKG = "com.hihonor.hnpanpayservice";
    private static final String SERVICE_CLS = "com.hihonor.hnpanpayservice.HwIFAAService";
    private static final int IFAA_VERSION_V4 = 4;
    private static final int ENABLE_TO_PAY = 1000;
    private static final int ID_NOT_ENROLLED = 1002;
    private static final long BIND_TIMEOUT_MS = 5000;
    private static final long CMD_TIMEOUT_MS = 10000;

    private final Context mAppContext;
    private final Object mBindLock = new Object();
    private final Object mCmdLock = new Object();
    private volatile IHwIFAAService mService;
    private CountDownLatch mBindLatch;

    private final ServiceConnection mConn = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            mService = IHwIFAAService.Stub.asInterface(service);
            Log.i(TAG, "Connected to HwIFAAService");
            CountDownLatch latch = mBindLatch;
            if (latch != null) {
                latch.countDown();
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            mService = null;
            Log.w(TAG, "Disconnected from HwIFAAService");
        }
    };

    public IFAAManagerV4Impl(Context context) {
        mAppContext = context != null ? context.getApplicationContext() : null;
    }

    private Context resolveContext(Context context) {
        if (context != null) {
            Context app = context.getApplicationContext();
            return app != null ? app : context;
        }
        return mAppContext;
    }

    private IHwIFAAService getService(Context context) {
        IHwIFAAService svc = mService;
        if (svc != null && svc.asBinder().isBinderAlive()) {
            return svc;
        }
        Context ctx = resolveContext(context);
        if (ctx == null) {
            Log.e(TAG, "Cannot bind HwIFAAService: null context");
            return null;
        }
        synchronized (mBindLock) {
            svc = mService;
            if (svc != null && svc.asBinder().isBinderAlive()) {
                return svc;
            }
            mBindLatch = new CountDownLatch(1);
            Intent intent = new Intent();
            intent.setComponent(new ComponentName(SERVICE_PKG, SERVICE_CLS));
            intent.setAction(SERVICE_CLS);
            boolean bound = false;
            try {
                bound = ctx.bindService(intent, mConn, Context.BIND_AUTO_CREATE);
            } catch (Exception e) {
                Log.e(TAG, "bindService failed", e);
            }
            if (!bound) {
                Log.e(TAG, "bindService returned false for " + SERVICE_CLS);
                return null;
            }
            try {
                mBindLatch.await(BIND_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return mService;
        }
    }

    @Override
    public int getSupportBIOTypes(Context context) {
        Context ctx = resolveContext(context);
        if (ctx == null) {
            return IFAA_AUTH_NONE;
        }
        FingerprintManager fm = ctx.getSystemService(FingerprintManager.class);
        if (fm != null && fm.isHardwareDetected()) {
            return IFAA_AUTH_INNER_FINGERPRINT;
        }
        return IFAA_AUTH_NONE;
    }

    @Override
    public int startBIOManager(Context context, int authType) {
        if (context == null || (authType & IFAA_AUTH_FINGERPRINT) == 0) {
            return IFAA_FAIL;
        }
        try {
            Intent intent = new Intent(Settings.ACTION_FINGERPRINT_ENROLL);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return IFAA_OK;
        } catch (Exception e) {
            try {
                Intent fallback = new Intent(Settings.ACTION_SECURITY_SETTINGS);
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(fallback);
                return IFAA_OK;
            } catch (Exception e2) {
                Log.e(TAG, "startBIOManager failed", e2);
                return IFAA_FAIL;
            }
        }
    }

    @Override
    public String getDeviceModel() {
        return SystemProperties.get("ro.product.fingerprintName", "HONOR-Z252");
    }

    @Override
    public int getVersion() {
        return IFAA_VERSION_V4;
    }

    @Override
    public byte[] processCmd(Context context, byte[] param) {
        return processCmdV2(context, param);
    }

    @Override
    public byte[] processCmdV2(Context context, byte[] param) {
        if (param == null || param.length == 0) {
            return null;
        }
        synchronized (mCmdLock) {
            IHwIFAAService svc = getService(context);
            if (svc == null) {
                Log.e(TAG, "processCmdV2: HwIFAAService unavailable");
                return null;
            }
            final CountDownLatch latch = new CountDownLatch(1);
            final AtomicReference<byte[]> result = new AtomicReference<>(null);
            IHwIFAAServiceCallBack cb = new IHwIFAAServiceCallBack.Stub() {
                @Override
                public void processCmdResult(int ret, byte[] out) {
                    if (ret == 0) {
                        result.set(out);
                    } else {
                        Log.w(TAG, "HwIFAAService returned error ret=" + ret);
                    }
                    latch.countDown();
                }
            };
            try {
                svc.processCmd(cb, param);
                if (!latch.await(CMD_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                    Log.e(TAG, "processCmdV2 timed out");
                }
            } catch (RemoteException e) {
                Log.e(TAG, "processCmdV2 RemoteException", e);
                mService = null;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return result.get();
        }
    }

    @Override
    public String getExtInfo(int authType, String keyExtInfo) {
        if (KEY_GET_SENSOR_LOCATION.equals(keyExtInfo)) {
            try {
                // Native HONOR WIN UDFPS bounds: center (636, 2127), radius 71 -> 142x142
                JSONObject fullView = new JSONObject();
                fullView.put("startX", 565);
                fullView.put("startY", 2056);
                fullView.put("width", 142);
                fullView.put("height", 142);
                fullView.put("unit", "px");
                fullView.put("navConflict", false);
                JSONObject root = new JSONObject();
                root.put("type", 0);
                root.put("fullView", fullView);
                return root.toString();
            } catch (Exception e) {
                Log.e(TAG, "getExtInfo json error", e);
            }
        }
        return "";
    }

    @Override
    public void setExtInfo(int authType, String keyExtInfo, String valExtInfo) {
        // No-op on AOSP UDFPS
    }

    @Override
    public int getEnabled(int type) {
        if ((type & IFAA_AUTH_FINGERPRINT) == 0) {
            return ID_NOT_ENROLLED;
        }
        int[] ids = getIDList(type);
        return (ids != null && ids.length > 0) ? ENABLE_TO_PAY : ID_NOT_ENROLLED;
    }

    @Override
    public int[] getIDList(int type) {
        if ((type & IFAA_AUTH_FINGERPRINT) == 0 || mAppContext == null) {
            return new int[0];
        }
        FingerprintManager fm = mAppContext.getSystemService(FingerprintManager.class);
        if (fm == null) {
            return new int[0];
        }
        List<Fingerprint> fps = fm.getEnrolledFingerprints();
        if (fps == null || fps.isEmpty()) {
            return new int[0];
        }
        int[] ids = new int[fps.size()];
        for (int i = 0; i < fps.size(); i++) {
            ids[i] = fps.get(i).getBiometricId();
        }
        return ids;
    }
}
