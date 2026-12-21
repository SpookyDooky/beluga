package com.beluga.properties.api;

import com.beluga.properties.api.security.ApiSecurityProperties;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;

@Validated
public class ApiProperties {

    @Valid
    private ApiSecurityProperties security = new ApiSecurityProperties();

    public ApiSecurityProperties getSecurity() {
        return security;
    }

    public void setSecurity(final ApiSecurityProperties security) {
        this.security = security;
    }
}
