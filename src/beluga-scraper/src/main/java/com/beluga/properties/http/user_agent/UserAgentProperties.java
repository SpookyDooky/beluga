package com.beluga.properties.http.user_agent;

import com.beluga.properties.http.user_agent.validation.HasOnlyOneUserAgentSource;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;

@Validated
@HasOnlyOneUserAgentSource
public class UserAgentProperties {

    @Valid
    private FixedUserAgentProperties fixed;
    @Valid
    private UserAgentRotationProperties rotation;

    public FixedUserAgentProperties getFixed() {
        return fixed;
    }

    public void setFixed(final FixedUserAgentProperties fixed) {
        this.fixed = fixed;
    }

    public UserAgentRotationProperties getRotation() {
        return rotation;
    }

    public void setRotation(final UserAgentRotationProperties rotation) {
        this.rotation = rotation;
    }
}
