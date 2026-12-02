package com.hihonor.securityserver;

import android.app.Application;
import android.os.ServiceManager;
import android.util.Log;

public class HonorHuksApp extends Application {
    private static final String TAG = "HonorHuksApp";

    @Override
    public void onCreate() {
        super.onCreate();
        HwKeystoreServiceImpl.setAppContext(this);
        try {
            HonorSecurityServer.register(this);
        } catch (Throwable tr) {
            Log.e(TAG, "Failed to register securityserver", tr);
        }
        Thread t = new Thread(() -> {
            for (int i = 0; i < 30; i++) {
                if (ServiceManager.checkService("ITeecService") != null) {
                    break;
                }
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
            try {
                boolean ok = HwKeystoreServiceImpl.startService();
                Log.i(TAG, "HwKeystoreServiceImpl.startService() returned " + ok);
            } catch (Throwable tr) {
                Log.e(TAG, "Failed to start HUKS keystore service", tr);
            }
        }, "HonorHuksStart");
        t.setDaemon(true);
        t.start();
    }
}
