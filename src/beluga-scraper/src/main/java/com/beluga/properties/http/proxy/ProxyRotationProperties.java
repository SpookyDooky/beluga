package com.beluga.properties.http.proxy;

import com.beluga.properties.http.proxy.validation.annotation.ValidProxyFile;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.validation.annotation.Validated;

import static com.beluga.properties.http.proxy.ProxyRotationStrategy.ROUND_ROBIN;

/**
 * Configures a rotation strategy for a list of proxies that are used for all outgoing requests.
 */
@Validated
public class ProxyRotationProperties {

    @NotBlank
    @ValidProxyFile
    private String file;
    @NotNull
    private ProxyRotationStrategy strategy = ROUND_ROBIN;

    public String getFile() {
        return file;
    }

    public void setFile(final String file) {
        this.file = file;
    }

    public ProxyRotationStrategy getStrategy() {
        return strategy;
    }

    public void setStrategy(final ProxyRotationStrategy strategy) {
        this.strategy = strategy;
    }
}
