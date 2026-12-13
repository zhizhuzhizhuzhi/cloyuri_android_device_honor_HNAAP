package org.cloyuri.honor.teeauth;

import android.content.Context;
import android.content.ComponentName;
import android.content.Intent;
import android.os.UserHandle;
import android.util.Slog;
import com.android.server.SystemService;
import com.hihonor.securityserver.HonorSecurityServer;

/** Publishes the OEM TEE certificate lookup before persistent applications start. */
public final class HonorTeeAuthService extends SystemService {
    public HonorTeeAuthService(Context context) { super(context); }

    @Override public void onStart() {
        HonorSecurityServer.register(getContext());
        publishBinderService(HonorDeviceIdentity.SERVICE_NAME, new HonorDeviceIdentity());
    }

    @Override public void onBootPhase(int phase) {
        if (phase != PHASE_THIRD_PARTY_APPS_CAN_START) return;
        Intent intent = new Intent().setComponent(new ComponentName(
                "com.hihonor.securityserver",
                "com.hihonor.securityserver.HwUniKeystoreService"));
        try {
            ComponentName started = getContext().startServiceAsUser(intent, UserHandle.SYSTEM);
            if (started == null) {
                Slog.e("HonorTeeAuthService", "Original HUKS service component is unavailable");
            }
        } catch (RuntimeException error) {
            Slog.e("HonorTeeAuthService", "Unable to start original HUKS service", error);
        }
    }
}
