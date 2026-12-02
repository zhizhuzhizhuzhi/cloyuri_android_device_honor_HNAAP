package org.ifaa.android.manager;

import android.compat.annotation.UnsupportedAppUsage;
import android.content.Context;

public class IFAAManagerFactory {
    private static volatile IFAAManagerV4Impl sInstance;

    @UnsupportedAppUsage
    public IFAAManagerFactory() {}

    @UnsupportedAppUsage
    public static IFAAManager getIFAAManager(Context context, int authType) {
        if (sInstance == null) {
            synchronized (IFAAManagerFactory.class) {
                if (sInstance == null) {
                    sInstance = new IFAAManagerV4Impl(context);
                }
            }
        }
        return sInstance;
    }
}
