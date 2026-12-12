package com.beluga.http.proxy.provider;

import com.beluga.http.proxy.model.ProxyConfiguration;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.beluga.test_utils.TestReflectionUtility.getField;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoundRobinProxyProviderTest {

    @Test
    void shouldGetProxiesInOrder() {
        final List<ProxyConfiguration> proxies = Instancio.ofList(ProxyConfiguration.class).size(3).create();
        final RoundRobinProxyProvider proxyProvider = new RoundRobinProxyProvider(proxies);

        assertSame(proxies.get(0), proxyProvider.getProxy());
        assertSame(proxies.get(1), proxyProvider.getProxy());
        assertSame(proxies.get(2), proxyProvider.getProxy());
    }

    @Test
    void shouldStartOverAfterLastProxy() {
        final List<ProxyConfiguration> proxies = Instancio.ofList(ProxyConfiguration.class).size(3).create();
        final RoundRobinProxyProvider proxyProvider = new RoundRobinProxyProvider(proxies);

        for (int i = 0; i < proxies.size(); i++) {
            proxyProvider.getProxy();
        }

        assertSame(proxies.get(0), proxyProvider.getProxy());
        assertSame(proxies.get(1), proxyProvider.getProxy());
    }

    @Test
    void shouldGetSameProxyForSingleProxy() {
        final List<ProxyConfiguration> proxies = Instancio.ofList(ProxyConfiguration.class).size(1).create();
        final RoundRobinProxyProvider proxyProvider = new RoundRobinProxyProvider(proxies);

        assertSame(proxies.getFirst(), proxyProvider.getProxy());
        assertSame(proxies.getFirst(), proxyProvider.getProxy());
    }

    @Test
    void shouldStayWithinProxiesWhenCounterOverflows() throws IllegalAccessException {
        final List<ProxyConfiguration> proxies = Instancio.ofList(ProxyConfiguration.class)
                .size(3)
                .create();
        final RoundRobinProxyProvider proxyProvider = new RoundRobinProxyProvider(proxies);

        final Field counterField = getField("counter", RoundRobinProxyProvider.class);
        counterField.setAccessible(true);

        final AtomicInteger counter = (AtomicInteger) counterField.get(proxyProvider);
        counter.set(Integer.MAX_VALUE);

        assertTrue(proxies.contains(proxyProvider.getProxy()));
        assertTrue(proxies.contains(proxyProvider.getProxy()));
    }

    @Test
    void shouldUseEveryProxyEquallyOftenWhenCalledConcurrently() throws InterruptedException, ExecutionException {
        final List<ProxyConfiguration> proxies = Instancio.ofList(ProxyConfiguration.class).size(3).create();
        final RoundRobinProxyProvider proxyProvider = new RoundRobinProxyProvider(proxies);

        final int callsPerProxy = 1_000;
        final List<Callable<ProxyConfiguration>> calls = new ArrayList<>();
        for (int i = 0; i < proxies.size() * callsPerProxy; i++) {
            calls.add(proxyProvider::getProxy);
        }

        final List<ProxyConfiguration> results = new ArrayList<>();
        try (final ExecutorService executorService = Executors.newFixedThreadPool(8)) {
            for (final Future<ProxyConfiguration> future : executorService.invokeAll(calls)) {
                results.add(future.get());
            }
        }

        final Map<ProxyConfiguration, Long> callsByProxy = results.stream()
                .collect(Collectors.groupingBy(
                        Function.identity(),
                        Collectors.counting()
                ));

        assertEquals(
                Map.of(
                        proxies.get(0), (long) callsPerProxy,
                        proxies.get(1), (long) callsPerProxy,
                        proxies.get(2), (long) callsPerProxy
                ),
                callsByProxy
        );
    }
}
