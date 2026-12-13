package org.ifaa.android.manager.internal;

import org.ifaa.android.manager.internal.IHwIFAAServiceCallBack;

// Preserve the OEM wire protocol without placing its Java classes on the boot class path.
@Descriptor(value="com.hihonor.hnpanpayservice.IHwIFAAService")
interface IHwIFAAService {
    void processCmd(IHwIFAAServiceCallBack callback, in byte[] param);
}
