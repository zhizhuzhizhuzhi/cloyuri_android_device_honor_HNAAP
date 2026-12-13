package com.hihonor.android.os;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;
import android.os.ServiceManager;
import android.util.Log;

/** Reads the OEM hardware identity through the system-server read-only broker. */
public final class Build {
    private static final String DESCRIPTOR = "org.cloyuri.honor.IDeviceIdentity";
    private Build() {}

    public static String getUDID() {
        if (Process.myUid() != Process.SYSTEM_UID
                || Binder.getCallingUid() != Process.SYSTEM_UID) {
            throw new SecurityException("OEM UDID is restricted to the system UID");
        }
        IBinder service = ServiceManager.checkService("honor_device_identity");
        if (service == null) {
            Log.w("HonorDeviceIdentity", "Identity broker is unavailable");
            return null;
        }
        Parcel request = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            request.writeInterfaceToken(DESCRIPTOR);
            if (!service.transact(IBinder.FIRST_CALL_TRANSACTION, request, reply, 0)) return null;
            reply.readException();
            return reply.readString();
        } catch (RemoteException | RuntimeException error) {
            Log.w("HonorDeviceIdentity", "Unable to read hardware identity", error);
            return null;
        } finally {
            reply.recycle();
            request.recycle();
        }
    }
}
