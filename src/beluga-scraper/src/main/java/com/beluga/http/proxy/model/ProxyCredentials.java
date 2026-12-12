package com.beluga.http.proxy.model;

public class ProxyCredentials {

    private final String username;
    private final String password;

    public ProxyCredentials(final String username,
                            final String password) {
        this.username = username;
        this.password = password;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }
}
