package com.beluga.properties.api.security;

import com.beluga.properties.api.security.validation.annotation.ValidApiSecurityKey;
import org.springframework.validation.annotation.Validated;

@Validated
public class ApiSecurityProperties {

    @ValidApiSecurityKey
    private String key;

    public String getKey() {
        return key;
    }

    public void setKey(final String key) {
        this.key = key;
    }

    public boolean hasKey() {
        return key != null;
    }
}
