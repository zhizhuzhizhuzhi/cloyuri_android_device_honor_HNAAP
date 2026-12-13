package com.hihonor.securityserver;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.ServiceManager;
import android.os.Process;
import android.os.UserHandle;
import android.util.Log;

/**
 * Minimal implementation of "securityserver" (IHwSecurityService + IHwSecurityDiagnosePlugin)
 * required by tee_auth_daemon (system_teecd) to query CA signing certificates via loadCertXmlApi.
 */
public final class HonorSecurityServer {
    private static final String TAG = "HonorSecurityServer";
    private static final String SERVICE_NAME = "securityserver";
    private static final String DESC_SECURITY = "hihonor.android.security.IHwSecurityService";
    private static final String DESC_DIAGNOSE = "hihonor.android.security.IHwSecurityDiagnosePlugin";
    private static final int TRANSACTION_QUERY_SECURITY_INTERFACE = 3;
    private static final int TRANSACTION_LOAD_CERT_XML_API = 11;

    private HonorSecurityServer() {}

    public static void register(Context context) {
        Context application = context.getApplicationContext();
        final Context appCtx = application != null ? application : context;
        final IBinder diagnoseBinder = new Binder() {
            @Override
            protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                    throws RemoteException {
                if (code == TRANSACTION_LOAD_CERT_XML_API) {
                    data.enforceInterface(DESC_DIAGNOSE);
                    String pkgName = data.readString();
                    int uid = data.readInt();
                    String certHex = resolveCertHexForCaller(
                            appCtx, pkgName, uid, Binder.getCallingUid());
                    reply.writeNoException();
                    reply.writeString(certHex);
                    return true;
                }
                return super.onTransact(code, data, reply, flags);
            }
        };

        final IBinder securityBinder = new Binder() {
            @Override
            protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                    throws RemoteException {
                if (code == TRANSACTION_QUERY_SECURITY_INTERFACE) {
                    data.enforceInterface(DESC_SECURITY);
                    int pluginId = data.readInt();
                    Log.d(TAG, "querySecurityInterface pluginId=" + pluginId);
                    reply.writeNoException();
                    reply.writeStrongBinder(pluginId == 2 ? diagnoseBinder : null);
                    return true;
                }
                return super.onTransact(code, data, reply, flags);
            }
        };

        ServiceManager.addService(SERVICE_NAME, securityBinder);
        Log.i(TAG, "Registered securityserver binder for tee_auth_daemon");
    }

    static String resolveCertHexForCaller(
            Context context, String pkgName, int uid, int callingUid) {
        // Match the stock diagnose plugin: only tee_auth_daemon's system UID
        // may resolve a certificate, and shell must never be an authenticated CA.
        if (callingUid != Process.SYSTEM_UID || uid < 0
                || UserHandle.getAppId(uid) == Process.SHELL_UID
                || pkgName == null || pkgName.isEmpty()) {
            return null;
        }
        try {
            PackageManager pm = context.getPackageManager();
            PackageInfo pi = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES);
            if (pi.applicationInfo == null
                    || UserHandle.getAppId(pi.applicationInfo.uid) != UserHandle.getAppId(uid)) {
                return null;
            }
            SigningInfo si = pi.signingInfo;
            if (si == null) {
                return null;
            }
            // Stock packages.xml lookup returns the active signer, not the first
            // historical certificate in a rotated signing lineage.
            Signature[] sigs = si.getApkContentsSigners();
            if (sigs != null && sigs.length > 0) {
                return sigs[0].toCharsString();
            }
        } catch (Exception e) {
            Log.w(TAG, "resolveCertHex failed for pkg=" + pkgName + " uid=" + uid, e);
        }
        return null;
    }
}
