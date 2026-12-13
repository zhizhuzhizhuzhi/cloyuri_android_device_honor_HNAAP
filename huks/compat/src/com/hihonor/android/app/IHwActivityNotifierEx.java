package com.hihonor.android.app;

import android.app.IHwActivityNotifier;
import android.os.Bundle;
import android.os.Handler;

/** Preserve the OEM callback ABI and its optional Handler dispatch. */
public class IHwActivityNotifierEx {
    private final Handler handler;
    private final IHwActivityNotifier notifier = new IHwActivityNotifier.Stub() {
        @Override public void call(Bundle extras) {
            if (handler == null) {
                IHwActivityNotifierEx.this.call(extras);
            } else {
                handler.post(() -> IHwActivityNotifierEx.this.call(extras));
            }
        }
    };

    public IHwActivityNotifierEx() { this(null); }
    public IHwActivityNotifierEx(Handler handler) { this.handler = handler; }
    public void call(Bundle extras) {}
    public IHwActivityNotifier getHwActivityNotifier() { return notifier; }
}
