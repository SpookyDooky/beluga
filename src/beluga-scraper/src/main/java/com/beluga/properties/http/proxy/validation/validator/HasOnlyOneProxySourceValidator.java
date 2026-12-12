package com.beluga.properties.http.proxy.validation.validator;

import com.beluga.properties.http.proxy.ProxyProperties;
import com.beluga.properties.http.proxy.validation.annotation.HasOnlyOneProxySource;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Validates that {@link ProxyProperties} has exactly one of fixed or rotation configured.
 */
public class HasOnlyOneProxySourceValidator implements ConstraintValidator<HasOnlyOneProxySource, ProxyProperties> {

    @Override
    public boolean isValid(final ProxyProperties proxyProperties,
                           final ConstraintValidatorContext context) {
        return proxyProperties.getFixed() == null ^ proxyProperties.getRotation() == null;
    }
}
