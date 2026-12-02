package org.ifaa.android.manager;

import android.compat.annotation.UnsupportedAppUsage;
import android.content.Context;

public abstract class IFAAManager {
    @UnsupportedAppUsage public static final int IFAA_AUTH_NONE = 0;
    @UnsupportedAppUsage public static final int IFAA_AUTH_FINGERPRINT = 1;
    @UnsupportedAppUsage public static final int IFAA_AUTH_IRIS = 2;
    @UnsupportedAppUsage public static final int IFAA_AUTH_FACE = 4;
    @UnsupportedAppUsage public static final int IFAA_AUTH_PIN_RESERVED = 8;
    @UnsupportedAppUsage public static final int IFAA_OK = 0;
    @UnsupportedAppUsage public static final int IFAA_FAIL = -1;
    @UnsupportedAppUsage public static final int IFAA_VERSION_BASIC = 1;

    @UnsupportedAppUsage
    public IFAAManager() {}

    @UnsupportedAppUsage
    public abstract int getSupportBIOTypes(Context context);

    @UnsupportedAppUsage
    public abstract int startBIOManager(Context context, int authType);

    @UnsupportedAppUsage
    public abstract String getDeviceModel();

    @UnsupportedAppUsage
    public abstract int getVersion();

    @UnsupportedAppUsage
    public byte[] processCmd(Context context, byte[] param) {
        return null;
    }
}
