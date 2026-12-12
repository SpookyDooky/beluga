package com.beluga.http.proxy.provider;

import com.beluga.http.proxy.model.ProxyConfiguration;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Provides proxies completely random.
 */
public class RandomProxyProvider extends ProxyProvider {

    private final List<ProxyConfiguration> proxies;

    public RandomProxyProvider(final List<ProxyConfiguration> proxies) {
        super();
        this.proxies = proxies;
    }

    @Override
    public ProxyConfiguration getProxy() {
        return proxies.get(ThreadLocalRandom.current().nextInt(proxies.size()));
    }
}
