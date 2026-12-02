    // Stock HONOR Health HAL can select the 5 V UCSI supply during SCP charging.
    // These are capability limits, never measurements of instantaneous power.
    private static int[] honorChargingCaps(boolean wired, long online, long voltageNowUv,
            long maxVoltageMv, long maxCurrentMa, long maxPowerMw) {
        if (!wired || online != 1 || voltageNowUv < 7_000_000
                || maxVoltageMv < 7_000 || maxVoltageMv > 50_000
                || maxCurrentMa < 100 || maxCurrentMa > 20_000
                || maxPowerMw < 5_000 || maxPowerMw > 1_000_000
                || voltageNowUv > maxVoltageMv * 1_000 + 1_000_000) {
            return null;
        }
        final long voltageUv = maxVoltageMv * 1_000;
        // Adapter maxima need not be simultaneously attainable. Bound the current
        // by HONOR's negotiated device/cable power limit before exposing the pair.
        final long currentUa = Math.min(maxCurrentMa * 1_000,
                maxPowerMw * 1_000_000_000L / voltageUv);
        if (currentUa <= 0 || currentUa > Integer.MAX_VALUE) return null;
        return new int[] {(int) voltageUv, (int) currentUa};
    }

    private static long readHonorChargingValue(String path) {
        try {
            return Long.parseLong(FileUtils.readTextFile(new java.io.File(path), 128, null).trim());
        } catch (java.io.IOException | NumberFormatException e) {
            return -1;
        }
    }

    private static void adjustHonorChargingLimits(HealthInfo info) {
        if (!"HNAAP".equals(Build.DEVICE)
                || !(info.chargerAcOnline || info.chargerUsbOnline)) return;
        final android.os.StrictMode.ThreadPolicy saved = android.os.StrictMode.allowThreadDiskReads();
        try {
            final String usb = "/sys/class/power_supply/usb/";
            if (readHonorChargingValue(usb + "online") != 1) return;
            final long voltageNow = readHonorChargingValue(usb + "voltage_now");
            if (voltageNow < 7_000_000) return;
            final String adapter = "/sys/class/hw_power/adapter/";
            final long maxVoltage = readHonorChargingValue(adapter + "max_volt");
            final long maxCurrent = readHonorChargingValue(adapter + "max_cur");
            final long maxPower = readHonorChargingValue("/sys/class/hw_power/power_ui/max_power");
            final int[] caps = honorChargingCaps(true,
                    readHonorChargingValue(usb + "online"), voltageNow,
                    maxVoltage, maxCurrent, maxPower);
            if (caps != null) {
                info.maxChargingVoltageMicrovolts = caps[0];
                info.maxChargingCurrentMicroamps = caps[1];
            }
        } finally {
            android.os.StrictMode.setThreadPolicy(saved);
        }
    }
