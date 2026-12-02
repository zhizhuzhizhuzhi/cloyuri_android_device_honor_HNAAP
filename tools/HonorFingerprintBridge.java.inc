    /** HNAAP OEM session exposes the AOSP v2 operations under an OEM descriptor. */
    private static final class HonorFingerprintBridge {
        private static final String HAL = "vendor.honor.hardware.biometrics.fingerprint.IFingerprint";
        private static final String SESSION = "vendor.honor.hardware.biometrics.fingerprint.ISession";
        private static final String V2_HASH = "c2f3b863b6dff925bc4451473ee6caa1aa304b8f";

        static IFingerprint connect() {
            final android.os.IBinder vendor = android.os.ServiceManager.checkService(HAL + "/default");
            if (vendor == null) {
                Slog.w("HonorFingerprintBridge", "OEM fingerprint HAL unavailable");
                return null;
            }
            Slog.i("HonorFingerprintBridge", "Using OEM fingerprint session with AOSP v2 ABI");
            return new IFingerprint() {
                @Override public android.os.IBinder asBinder() { return vendor; }
                @Override public android.hardware.biometrics.fingerprint.SensorProps[] getSensorProps()
                        throws android.os.RemoteException {
                    final android.os.Parcel in = android.os.Parcel.obtain(vendor);
                    final android.os.Parcel out = android.os.Parcel.obtain();
                    try {
                        in.writeInterfaceToken(HAL);
                        if (!vendor.transact(1, in, out, 0)) throw new android.os.RemoteException("getSensorProps unsupported");
                        out.readException();
                        return out.createTypedArray(android.hardware.biometrics.fingerprint.SensorProps.CREATOR);
                    } finally { in.recycle(); out.recycle(); }
                }
                @Override public android.hardware.biometrics.fingerprint.ISession createSession(
                        int sensorId, int userId,
                        android.hardware.biometrics.fingerprint.ISessionCallback callback)
                        throws android.os.RemoteException {
                    final android.os.Parcel in = android.os.Parcel.obtain(vendor);
                    final android.os.Parcel out = android.os.Parcel.obtain();
                    try {
                        in.writeInterfaceToken(HAL);
                        final OemSessionState state = new OemSessionState();
                        final CallbackRelay relay = new CallbackRelay(callback.asBinder(), state);
                        in.writeInt(sensorId); in.writeInt(userId); in.writeStrongBinder(relay);
                        if (!vendor.transact(2, in, out, 0)) throw new android.os.RemoteException("createSession unsupported");
                        out.readException();
                        final android.os.IBinder session = out.readStrongBinder();
                        if (session == null) throw new android.os.RemoteException("OEM session null");
                        return android.hardware.biometrics.fingerprint.ISession.Stub.asInterface(
                                new SessionRelay(session, state));
                    } finally { in.recycle(); out.recycle(); }
                }
                @Override public int getInterfaceVersion() { return 2; }
                @Override public String getInterfaceHash() { return V2_HASH; }
            };
        }

        private static final class SessionRelay extends android.os.Binder {
            private final android.os.IBinder mVendor;
            private final OemSessionState mState;
            SessionRelay(android.os.IBinder vendor, OemSessionState state) {
                mVendor = android.os.Binder.allowBlocking(vendor);
                mState = state; state.vendor = mVendor;
            }
            @Override protected boolean onTransact(int code, android.os.Parcel in,
                    android.os.Parcel out, int flags) throws android.os.RemoteException {
                if (code == INTERFACE_TRANSACTION) {
                    out.writeString(android.hardware.biometrics.fingerprint.ISession.DESCRIPTOR);
                    return true;
                }
                in.enforceInterface(android.hardware.biometrics.fingerprint.ISession.DESCRIPTOR);
                if (code == 16777215) { out.writeNoException(); out.writeInt(2); return true; }
                if (code == 16777214) { out.writeNoException(); out.writeString(V2_HASH); return true; }
                // The OEM's first twenty methods match AOSP v2 exactly. Later codes are OEM-only;
                // never reinterpret v3 operations as calibration commands or template operations.
                if (code < 1 || code > 20) return false;
                final boolean cancellable = code == 3 || code == 4 || code == 15 || code == 16;
                if (cancellable) mState.begin(code == 3 || code == 16);
                if (code == 11) mState.finishAsync();
                final android.os.Parcel translated = android.os.Parcel.obtain(mVendor);
                try {
                    translated.writeInterfaceToken(SESSION);
                    translated.appendFrom(in, in.dataPosition(), in.dataAvail());
                    if (!cancellable) return mVendor.transact(code, translated, out, flags);
                    final android.os.Parcel result = android.os.Parcel.obtain();
                    try {
                        if (!mVendor.transact(code, translated, result, flags)) {
                            mState.finishAsync(); return false;
                        }
                        result.readException();
                        final android.os.IBinder cancellation = result.readStrongBinder();
                        out.writeNoException();
                        out.writeStrongBinder(cancellation == null ? null :
                                new CancellationRelay(cancellation, mState));
                        return true;
                    } catch (android.os.RemoteException | RuntimeException e) {
                        mState.finishAsync(); throw e;
                    } finally { result.recycle(); }
                } finally { translated.recycle(); }
            }
        }

        private static final class OemSessionState {
            volatile android.os.IBinder vendor;
            private volatile int generation;
            private boolean active;
            synchronized void begin(boolean enroll) {
                // A queued terminal callback from the old operation may lose its generation
                // race to this new operation. Release its power hold before replacing it.
                if (active) command(0);
                ++generation;
                active = true;
                // OEM commands 0/1 only write the THP udfp_enable power gate.
                // Authentication needs this too, or suspend powers off the touch IRQ path.
                command(1);
                touch(true);
                Slog.i("HonorFingerprintBridge", "OEM operation ready: enroll=" + enroll);
            }
            void finishAsync() {
                final int token = generation;
                com.android.internal.os.BackgroundThread.getHandler().post(() -> {
                    synchronized (this) {
                        if (!active || generation != token) return;
                        active = false;
                        command(0);
                        touch(false);
                        Slog.i("HonorFingerprintBridge", "OEM operation released");
                    }
                });
            }
            private void command(int value) {
                final android.os.Parcel in = android.os.Parcel.obtain(vendor);
                final android.os.Parcel out = android.os.Parcel.obtain();
                try {
                    in.writeInterfaceToken(SESSION); in.writeInt(value);
                    if (!vendor.transact(26, in, out, 0)) throw new android.os.RemoteException("OEM command unsupported");
                    out.readException();
                    Slog.i("HonorFingerprintBridge", "OEM command " + value + " result=" + out.readInt());
                } catch (android.os.RemoteException | RuntimeException e) {
                    Slog.e("HonorFingerprintBridge", "OEM preparation command failed", e);
                } finally { in.recycle(); out.recycle(); }
            }
            private void touch(boolean enabled) {
                final String descriptor = "vendor.honor.hardware.tp.ITouchscreen";
                final android.os.IBinder tp = android.os.ServiceManager.checkService(descriptor + "/default");
                if (tp == null) { Slog.e("HonorFingerprintBridge", "OEM touchscreen HAL unavailable"); return; }
                android.os.Binder.allowBlocking(tp);
                final android.os.Parcel in = android.os.Parcel.obtain(tp);
                final android.os.Parcel out = android.os.Parcel.obtain();
                try {
                    in.writeInterfaceToken(descriptor); in.writeInt(2);
                    in.writeString(enabled ? "1,1" : "1,0");
                    if (!tp.transact(1, in, out, 0)) throw new android.os.RemoteException("Touch feature unsupported");
                    out.readException();
                    Slog.i("HonorFingerprintBridge", "OEM touch " + enabled + " result=" + out.readInt());
                } catch (android.os.RemoteException | RuntimeException e) {
                    Slog.e("HonorFingerprintBridge", "OEM touchscreen operation failed", e);
                } finally { in.recycle(); out.recycle(); }
            }
        }
        private static final class CallbackRelay extends android.os.Binder {
            private final android.os.IBinder original;
            private final OemSessionState state;
            CallbackRelay(android.os.IBinder target, OemSessionState sessionState) {
                original = target; state = sessionState; markVintfStability();
            }
            @Override protected boolean onTransact(int code, android.os.Parcel data,
                    android.os.Parcel reply, int flags) throws android.os.RemoteException {
                if (code == INTERFACE_TRANSACTION) {
                    reply.writeString(android.hardware.biometrics.fingerprint.ISessionCallback.DESCRIPTOR);
                    return true;
                }
                final int start = data.dataPosition();
                data.enforceInterface(android.hardware.biometrics.fingerprint.ISessionCallback.DESCRIPTOR);
                boolean finished = code == 4 || code == 6 || code == 8 || code == 9 || code == 16;
                if (code == 3 || code == 4) {
                    final int info = data.readByte();
                    final int vendorCode = data.readInt();
                    Slog.i("HonorFingerprintBridge", "OEM callback " + code
                            + " info=" + info + " vendor=" + vendorCode);
                }
                if (code == 5) {
                    data.readInt();
                    final int remaining = data.readInt();
                    finished = remaining == 0;
                    Slog.i("HonorFingerprintBridge", "OEM enrollment remaining=" + remaining);
                }
                data.setDataPosition(start);
                // Cleanup runs off the HAL callback thread, preserving callback/HAT bytes verbatim.
                if (finished) state.finishAsync();
                return original.transact(code, data, reply, flags);
            }
        }
        private static final class CancellationRelay extends android.os.Binder {
            private final android.os.IBinder original;
            private final OemSessionState state;
            CancellationRelay(android.os.IBinder target, OemSessionState sessionState) {
                original = android.os.Binder.allowBlocking(target); state = sessionState;
            }
            @Override protected boolean onTransact(int code, android.os.Parcel data,
                    android.os.Parcel reply, int flags) throws android.os.RemoteException {
                try { return original.transact(code, data, reply, flags); }
                finally { if (code == 1) state.finishAsync(); }
            }
        }
    }
