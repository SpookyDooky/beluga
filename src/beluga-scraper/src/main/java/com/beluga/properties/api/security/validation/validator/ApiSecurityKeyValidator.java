package com.beluga.properties.api.security.validation.validator;

import com.beluga.properties.api.security.validation.annotation.ValidApiSecurityKey;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Validates if a configured api security key is valid or not.
 */
public class ApiSecurityKeyValidator implements ConstraintValidator<ValidApiSecurityKey, String> {
    @Override
    public boolean isValid(final String securityKey,
                           final ConstraintValidatorContext context) {
        return securityKey == null || !securityKey.isBlank();
    }
}
