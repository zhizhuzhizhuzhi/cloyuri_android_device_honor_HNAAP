package org.cloyuri.test.honoridentity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
/** Allows the identity diagnostic to run before credential storage is unlocked. */
public final class IdentityReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String identity = com.hihonor.android.os.Build.getUDID();
        Log.i("HonorDeviceIdentity", "Identity available: " + (identity != null));
    }
}
