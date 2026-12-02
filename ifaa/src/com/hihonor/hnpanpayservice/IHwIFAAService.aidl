package com.hihonor.hnpanpayservice;

import com.hihonor.hnpanpayservice.IHwIFAAServiceCallBack;

interface IHwIFAAService {
    void processCmd(IHwIFAAServiceCallBack callback, in byte[] param);
}
