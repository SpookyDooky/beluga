package com.beluga.http.proxy.provider;

import com.beluga.http.proxy.model.ProxyConfiguration;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Provides proxies using round-robin.
 */
public class RoundRobinProxyProvider extends ProxyProvider {

    private final AtomicInteger counter = new AtomicInteger();
    private final List<ProxyConfiguration> proxies;

    public RoundRobinProxyProvider(final List<ProxyConfiguration> proxies) {
        super();
        this.proxies = proxies;
    }

    @Override
    public ProxyConfiguration getProxy() {
        return proxies.get(Math.floorMod(counter.getAndIncrement(), proxies.size()));
    }
}
