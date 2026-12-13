package com.hihonor.android.os;
import android.os.IBinder;
import android.os.ServiceManager;
public final class ServiceManagerEx {
    private ServiceManagerEx() {}
    public static IBinder getService(String name) { return ServiceManager.getService(name); }
    public static void addService(String name, IBinder service) {
        ServiceManager.addService(name, service);
    }
}
