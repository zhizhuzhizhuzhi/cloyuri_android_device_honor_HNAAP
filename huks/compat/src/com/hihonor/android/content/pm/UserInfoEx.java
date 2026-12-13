package com.hihonor.android.content.pm;
import android.content.pm.UserInfo;
public final class UserInfoEx {
    private final UserInfo info;
    public UserInfoEx(UserInfo info) { this.info = info; }
    public int getUserInfoId() { return info.id; }
}
