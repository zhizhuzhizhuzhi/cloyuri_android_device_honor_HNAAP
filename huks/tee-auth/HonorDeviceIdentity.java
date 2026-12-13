package org.cloyuri.honor.teeauth;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;
import android.os.ServiceManager;
import android.util.Log;

/** OEM device identity accessor used by the original HUKS service. */
final class HonorDeviceIdentity extends Binder {
    private static final String DESCRIPTOR =
            "vendor.honor.hardware.hwfactoryinterface.IHwFactoryInterface";
    private static final String SERVICE = DESCRIPTOR + "/hwfactoryinterface_hal";
    // Stock libudidjni calls getDeviceInfo(8); the V1 AIDL transaction is 8.
    private static final int GET_DEVICE_INFO = 8;
    private static final int DEVICE_INFO_UDID = 8;

    private static final String BROKER_DESCRIPTOR = "org.cloyuri.honor.IDeviceIdentity";
    static final String SERVICE_NAME = "honor_device_identity";

    @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
            throws RemoteException {
        if (code == INTERFACE_TRANSACTION) {
            reply.writeString(BROKER_DESCRIPTOR);
            return true;
        }
        if (code != FIRST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags);
        data.enforceInterface(BROKER_DESCRIPTOR);
        data.enforceNoDataAvail();
        if (Binder.getCallingUid() != Process.SYSTEM_UID) {
            throw new SecurityException("OEM identity is restricted to the system UID");
        }
        long identity = Binder.clearCallingIdentity();
        try {
            String udid = readHardwareIdentity();
            reply.writeNoException();
            reply.writeString(udid);
            return true;
        } finally {
            Binder.restoreCallingIdentity(identity);
        }
    }

    private static String readHardwareIdentity() {
        if (Process.myUid() != Process.SYSTEM_UID
                || Binder.getCallingUid() != Process.SYSTEM_UID) {
            throw new SecurityException("OEM UDID is restricted to the system UID");
        }
        IBinder service = ServiceManager.checkService(SERVICE);
        if (service == null) {
            Log.w("HonorDeviceIdentity", "Factory identity service is unavailable");
            return null;
        }
        Parcel request = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            request.writeInterfaceToken(DESCRIPTOR);
            request.writeInt(DEVICE_INFO_UDID);
            if (!service.transact(GET_DEVICE_INFO, request, reply, 0)) {
                Log.w("HonorDeviceIdentity", "Factory identity transaction is unsupported");
                return null;
            }
            reply.readException();
            if (reply.readInt() != 1) return null;
            int start = reply.dataPosition();
            int size = reply.readInt();
            // IFacIntStr: sized stable-AIDL parcelable, status, UTF-16 string.
            if (size < 12 || size > reply.dataSize() - start) {
                Log.w("HonorDeviceIdentity", "Invalid factory identity response size");
                return null;
            }
            int status = reply.readInt();
            String value = reply.readString();
            if (reply.dataPosition() > start + size || status != 0
                    || value == null || value.isEmpty()) {
                Log.w("HonorDeviceIdentity", "Factory identity response is unavailable");
                return null;
            }
            return value;
        } catch (RemoteException | RuntimeException error) {
            Log.w("HonorDeviceIdentity", "Unable to read factory identity", error);
            return null;
        } finally {
            reply.recycle();
            request.recycle();
        }
    }
}
