package org.ifaa.android.manager.internal;

// Preserve the OEM wire protocol without placing its Java classes on the boot class path.
@Descriptor(value="com.hihonor.hnpanpayservice.IHwIFAAServiceCallBack")
interface IHwIFAAServiceCallBack {
    void processCmdResult(int ret, in byte[] param);
}
