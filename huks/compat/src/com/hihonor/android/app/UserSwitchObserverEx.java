package com.hihonor.android.app;
import android.app.UserSwitchObserver;
public class UserSwitchObserverEx {
    final UserSwitchObserver observer = new UserSwitchObserver() {
        @Override public void onUserSwitchComplete(int userId) {
            UserSwitchObserverEx.this.onUserSwitchComplete(userId);
        }
    };
    public void onUserSwitchComplete(int userId) {}
}
