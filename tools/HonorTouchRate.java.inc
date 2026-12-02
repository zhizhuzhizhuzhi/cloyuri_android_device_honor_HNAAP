    private boolean mHonorTouchDisplayOn;

    private void initHonorTouchRateController() {
        if (!"HNAAP".equals(android.os.SystemProperties.get("ro.product.device"))) {
            return;
        }
        final android.hardware.display.DisplayManager dm =
                mContext.getSystemService(android.hardware.display.DisplayManager.class);
        if (dm == null) {
            return;
        }
        final android.os.HandlerThread thread = new android.os.HandlerThread("HonorTouchRate");
        thread.start();
        final android.os.Handler handler = new android.os.Handler(thread.getLooper());
        final Runnable applyTask = new Runnable() {
            @Override
            public void run() {
                final android.view.Display display = dm.getDisplay(android.view.Display.DEFAULT_DISPLAY);
                if (display == null || display.getState() != android.view.Display.STATE_ON) {
                    return;
                }
                final android.os.IBinder binder = android.os.ServiceManager.checkService(
                        "vendor.honor.hardware.aptouch.IAptouch/default");
                if (binder == null) {
                    android.util.Slog.w("HonorTouchRate", "IAptouch service unavailable");
                    return;
                }
                final android.os.Parcel in = android.os.Parcel.obtain();
                final android.os.Parcel out = android.os.Parcel.obtain();
                try {
                    in.writeInterfaceToken("vendor.honor.hardware.aptouch.IAptouch");
                    in.writeString("force_scanmode");
                    in.writeString("freq:-1+rate:1");
                    if (binder.transact(1, in, out, 0)) {
                        out.readException();
                        final String reply = out.readString();
                        android.util.Slog.i("HonorTouchRate", "Applied 480Hz scanmode: " + reply);
                    } else {
                        android.util.Slog.w("HonorTouchRate", "IAptouch transact returned false");
                    }
                } catch (Throwable t) {
                    android.util.Slog.w("HonorTouchRate", "Failed to apply 480Hz scanmode", t);
                } finally {
                    out.recycle();
                    in.recycle();
                }
            }
        };
        handler.post(() -> {
            dm.registerDisplayListener(new android.hardware.display.DisplayManager.DisplayListener() {
                @Override
                public void onDisplayAdded(int displayId) {}

                @Override
                public void onDisplayRemoved(int displayId) {}

                @Override
                public void onDisplayChanged(int displayId) {
                    if (displayId != android.view.Display.DEFAULT_DISPLAY) {
                        return;
                    }
                    final android.view.Display display =
                            dm.getDisplay(android.view.Display.DEFAULT_DISPLAY);
                    final boolean isOn =
                            display != null && display.getState() == android.view.Display.STATE_ON;
                    if (isOn && !mHonorTouchDisplayOn) {
                        mHonorTouchDisplayOn = true;
                        handler.removeCallbacks(applyTask);
                        handler.postDelayed(applyTask, 1000L);
                    } else if (!isOn && mHonorTouchDisplayOn) {
                        mHonorTouchDisplayOn = false;
                        handler.removeCallbacks(applyTask);
                    }
                }
            }, handler);
            final android.view.Display display = dm.getDisplay(android.view.Display.DEFAULT_DISPLAY);
            if (display != null && display.getState() == android.view.Display.STATE_ON) {
                mHonorTouchDisplayOn = true;
                handler.postDelayed(applyTask, 1000L);
            }
        });
    }
