package com.beluga.http.user_agent.provider;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Provides user-agents in using round-robin.
 */
public class RoundRobinUserAgentProvider extends UserAgentProvider {

    private final List<String> userAgents;
    private final AtomicInteger counter = new AtomicInteger();

    public RoundRobinUserAgentProvider(final List<String> userAgents) {
        super();
        this.userAgents = userAgents;
    }

    @Override
    public String getUserAgent() {
        return userAgents.get(Math.floorMod(counter.getAndIncrement(), userAgents.size()));
    }
}
