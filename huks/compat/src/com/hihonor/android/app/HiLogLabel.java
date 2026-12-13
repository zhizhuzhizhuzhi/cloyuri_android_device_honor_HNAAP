package com.hihonor.android.app;
public final class HiLogLabel {
    final int type;
    final int domain;
    final String tag;
    public HiLogLabel(int type, int domain, String tag) {
        this.type = type;
        this.domain = domain;
        this.tag = tag;
    }
}
