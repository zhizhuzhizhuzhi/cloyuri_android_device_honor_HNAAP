package com.hihonor.securityserver;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.IBinder;
import android.os.ServiceManager;
import android.util.Log;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

public class HwKeystoreServiceImpl {
    private static final String TAG = "HwKeystoreServiceImpl";
    private static volatile Context sContext;
    private static volatile boolean sLibLoaded;

    public static class AttestationPackInfo {
        public String packageName;
        public int version;
        public String[] signatures;

        public AttestationPackInfo(String packageName, int version, String[] signatures) {
            this.packageName = packageName;
            this.version = version;
            this.signatures = signatures;
        }
    }

    public static void setAppContext(Context context) {
        sContext = context != null ? context.getApplicationContext() : null;
    }

    private static synchronized boolean ensureLoaded() {
        if (sLibLoaded) {
            return true;
        }
        try {
            System.loadLibrary("hwkeystore_jni");
            sLibLoaded = true;
            return true;
        } catch (Throwable t) {
            Log.e(TAG, "System.loadLibrary(hwkeystore_jni) failed", t);
            return false;
        }
    }

    public static boolean startService() {
        if (!ensureLoaded()) {
            return false;
        }
        IBinder binder = serviceStartJNI();
        if (binder == null) {
            Log.e(TAG, "serviceStartJNI() returned null binder");
            return false;
        }
        ServiceManager.addService("com.hihonor.security.IHwKeystoreService", binder);
        Log.i(TAG, "Registered com.hihonor.security.IHwKeystoreService");
        return true;
    }

    public static native IBinder serviceStartJNI();

    public static native void onPackageRemoved(int userId, int appId, String packageName);

    public static native int storeUdid(String udid);

    public static native void initAsset(int userId, boolean flag);

    public static native void onUserEventFound(int event, int userId);

    public static AttestationPackInfo buildAttestInfo(int uid, String pkgName) {
        Context ctx = sContext;
        if (ctx == null) {
            return null;
        }
        PackageManager pm = ctx.getPackageManager();
        if (pm == null) {
            return null;
        }
        String pkg = pkgName;
        if (pkg == null || pkg.isEmpty()) {
            String[] pkgs = pm.getPackagesForUid(uid);
            if (pkgs != null && pkgs.length > 0) {
                pkg = pkgs[0];
            }
        }
        if (pkg == null || pkg.isEmpty()) {
            return null;
        }
        try {
            PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES);
            int version = (int) pi.getLongVersionCode();
            String[] sigs = extractCertHashes(pi);
            return new AttestationPackInfo(pkg, version, sigs);
        } catch (Exception e) {
            Log.w(TAG, "buildAttestInfo failed for uid=" + uid + " pkg=" + pkg, e);
            return null;
        }
    }

    public static String getPackageNameByPid(int pid) {
        Context ctx = sContext;
        if (ctx == null) {
            return "";
        }
        ActivityManager am = ctx.getSystemService(ActivityManager.class);
        if (am == null) {
            return "";
        }
        List<ActivityManager.RunningAppProcessInfo> procs = am.getRunningAppProcesses();
        if (procs != null) {
            for (ActivityManager.RunningAppProcessInfo info : procs) {
                if (info.pid == pid) {
                    if (info.pkgList != null && info.pkgList.length > 0) {
                        return info.pkgList[0];
                    }
                    return info.processName != null ? info.processName : "";
                }
            }
        }
        return "";
    }

    public static String getPublicKeyByPid(int pid) {
        String pkg = getPackageNameByPid(pid);
        if (pkg == null || pkg.isEmpty() || sContext == null) {
            return "";
        }
        try {
            PackageInfo pi = sContext.getPackageManager().getPackageInfo(
                    pkg, PackageManager.GET_SIGNING_CERTIFICATES);
            String[] sigs = extractCertHashes(pi);
            return sigs.length > 0 ? sigs[0] : "";
        } catch (Exception e) {
            Log.w(TAG, "getPublicKeyByPid failed for pid=" + pid, e);
            return "";
        }
    }

    public static String getOldPublicKey() {
        return "";
    }

    public static boolean checkPublicKey(String pkg, int uid) {
        return true;
    }

    public static ArrayList<String> getPackageNameByScence(String scene) {
        return new ArrayList<>();
    }

    private static String[] extractCertHashes(PackageInfo pi) {
        Signature[] raw = null;
        SigningInfo si = pi.signingInfo;
        if (si != null) {
            raw = si.hasMultipleSigners() ? si.getApkContentsSigners() : si.getSigningCertificateHistory();
        }
        if (raw == null || raw.length == 0) {
            return new String[0];
        }
        String[] out = new String[raw.length];
        for (int i = 0; i < raw.length; i++) {
            out[i] = sha256Hex(raw[i].toByteArray());
        }
        return out;
    }

    private static String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(data);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
