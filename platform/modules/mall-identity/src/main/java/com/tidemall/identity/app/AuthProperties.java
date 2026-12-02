package com.tidemall.identity.app;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Component
@ConfigurationProperties(prefix = "tidemall.auth")
public class AuthProperties {

    private String domain = "localhost";
    private Duration nonceTtl = Duration.ofMinutes(5);
    private List<String> bootstrapAdminWallets = new ArrayList<>();

    public String getDomain() {
        return domain;
    }

    public void setDomain(String domain) {
        this.domain = domain;
    }

    public Duration getNonceTtl() {
        return nonceTtl;
    }

    public void setNonceTtl(Duration nonceTtl) {
        this.nonceTtl = nonceTtl;
    }

    public List<String> getBootstrapAdminWallets() {
        return bootstrapAdminWallets;
    }

    public void setBootstrapAdminWallets(List<String> bootstrapAdminWallets) {
        this.bootstrapAdminWallets = bootstrapAdminWallets == null ? new ArrayList<>() : bootstrapAdminWallets;
    }
}
