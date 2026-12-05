package com.beluga.properties.http.proxy;

import com.beluga.properties.http.proxy.validation.annotation.HasOnlyOneProxySource;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;

/**
 * Used to configure proxy usage for outgoing requests.
 */
@Validated
@HasOnlyOneProxySource
public class ProxyProperties {

    @Valid
    private FixedProxyProperties fixed;
    @Valid
    private ProxyRotationProperties rotation;

    public FixedProxyProperties getFixed() {
        return fixed;
    }

    public void setFixed(final FixedProxyProperties fixed) {
        this.fixed = fixed;
    }

    public ProxyRotationProperties getRotation() {
        return rotation;
    }

    public void setRotation(final ProxyRotationProperties rotation) {
        this.rotation = rotation;
    }
}
