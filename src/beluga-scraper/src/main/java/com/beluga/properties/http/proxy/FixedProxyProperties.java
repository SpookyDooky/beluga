package com.beluga.properties.http.proxy;

import jakarta.validation.constraints.NotBlank;
import org.springframework.validation.annotation.Validated;

/**
 * Configures a single fixed proxy that is used for all outgoing requests.
 */
@Validated
public class FixedProxyProperties {

    @NotBlank
    private String value;

    public String getValue() {
        return value;
    }

    public void setValue(final String value) {
        this.value = value;
    }
}
