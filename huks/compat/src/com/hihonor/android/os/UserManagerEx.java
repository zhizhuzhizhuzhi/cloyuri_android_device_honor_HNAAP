package com.hihonor.android.os;
import android.os.UserManager;
import android.content.pm.UserInfo;
import com.hihonor.android.content.pm.UserInfoEx;
import java.util.ArrayList;
import java.util.List;
public final class UserManagerEx {
    private UserManagerEx() {}
    public static List<UserInfoEx> getUsers(UserManager manager) {
        List<UserInfoEx> result = new ArrayList<>();
        for (UserInfo user : manager.getUsers()) result.add(new UserInfoEx(user));
        return result;
    }
}
