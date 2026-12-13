package com.hihonor.android.os;
import android.os.UserHandle;
public final class UserHandleEx {
    public static final UserHandle ALL = UserHandle.ALL;
    public UserHandleEx() {}
    public static int myUserId() { return UserHandle.myUserId(); }
    public static int getUserId(int uid) { return UserHandle.getUserId(uid); }
}
