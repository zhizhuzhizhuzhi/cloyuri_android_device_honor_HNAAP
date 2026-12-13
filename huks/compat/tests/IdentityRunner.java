package org.cloyuri.test.honoridentity;

import android.app.Instrumentation;
import android.os.Bundle;

public final class IdentityRunner extends Instrumentation {
    @Override public void onCreate(Bundle arguments) { start(); }
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            String identity = com.hihonor.android.os.Build.getUDID();
            if (identity == null || identity.isEmpty()) {
                throw new AssertionError("Factory HAL did not return a device identity");
            }
            result.putBoolean("identityAvailable", true);
            result.putInt("identityLength", identity.length());
            result.putInt("uid", android.os.Process.myUid());
            finish(-1, result);
        } catch (Throwable error) {
            result.putString("failure", error.toString());
            finish(0, result);
        }
    }
}
