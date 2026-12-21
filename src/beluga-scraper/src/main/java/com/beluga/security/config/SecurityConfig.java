package com.beluga.security.config;

import com.beluga.logging.ContextLogger;
import com.beluga.properties.BelugaScraperProperties;
import com.beluga.properties.api.security.ApiSecurityProperties;
import com.beluga.security.config.conditionals.annotation.IsApiSecurityKeyConfigured;
import com.beluga.security.filter.AuthenticationFilter;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;

@Configuration
public class SecurityConfig {

    private final ContextLogger logger;
    private final ApiSecurityProperties apiSecurityProperties;

    public SecurityConfig(final ContextLogger logger,
                          final BelugaScraperProperties belugaScraperProperties) {
        this.logger = logger;
        this.apiSecurityProperties = belugaScraperProperties.getApi().getSecurity();
    }

    @Bean
    @IsApiSecurityKeyConfigured
    public AuthenticationFilter authenticationFilter() {
        return new AuthenticationFilter(apiSecurityProperties.getKey());
    }

    @EventListener(ApplicationReadyEvent.class)
    public void warnWhenApiIsUnauthenticated() {
        if (!apiSecurityProperties.hasKey()) {
            logger.warn("No API security key is configured: API is unauthenticated. Set beluga.api.security.key to protect it.");
        }
    }
}
