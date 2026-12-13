package com.hihonor.android.content;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.UserHandle;
public final class ContextEx {
    private ContextEx() {}
    public static Intent registerReceiverAsUser(Context context, BroadcastReceiver receiver,
            UserHandle user, IntentFilter filter, String permission, Handler scheduler, int flags) {
        return context.registerReceiverAsUser(receiver, user, filter, permission, scheduler, flags);
    }
}
