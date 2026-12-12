package com.beluga.http.proxy.provider;

import com.beluga.http.proxy.model.ProxyConfiguration;

public abstract class ProxyProvider {
    public abstract ProxyConfiguration getProxy();
}
