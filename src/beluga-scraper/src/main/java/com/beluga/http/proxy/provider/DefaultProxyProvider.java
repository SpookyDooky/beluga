package com.beluga.http.proxy.provider;

import com.beluga.properties.http.proxy.ProxyProperties;

import java.net.Proxy;

import static java.net.Proxy.NO_PROXY;

/**
 * Used when no configuration for {@link ProxyProperties} is present. This returns a proxy that indicates
 * that no proxy should be used.
 */
public class DefaultProxyProvider extends ProxyProvider {
    @Override
    public Proxy getProxy() {
        return NO_PROXY;
    }
}
