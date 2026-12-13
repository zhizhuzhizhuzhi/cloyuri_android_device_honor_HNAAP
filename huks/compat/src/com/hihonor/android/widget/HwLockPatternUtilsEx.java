package com.hihonor.android.widget;
import android.content.Context;
import com.android.internal.widget.LockPatternUtils;
public final class HwLockPatternUtilsEx {
    private final LockPatternUtils utils;
    public HwLockPatternUtilsEx(Context context) { utils = new LockPatternUtils(context); }
    public int getKeyguardStoredPasswordQuality(int userId) {
        return utils.getKeyguardStoredPasswordQuality(userId);
    }
}
