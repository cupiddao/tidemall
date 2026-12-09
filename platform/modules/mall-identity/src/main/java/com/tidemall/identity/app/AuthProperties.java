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
    /** 首次部署使用的全局邀请码；使用后不绑定上级，建议引导首批用户后移除。 */
    private String initialInviteCode;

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

    public String getInitialInviteCode() {
        return initialInviteCode;
    }

    public void setInitialInviteCode(String initialInviteCode) {
        this.initialInviteCode = initialInviteCode == null ? null : initialInviteCode.trim();
    }

    public List<String> getBootstrapAdminWallets() {
        return bootstrapAdminWallets;
    }

    public void setBootstrapAdminWallets(List<String> bootstrapAdminWallets) {
        this.bootstrapAdminWallets = bootstrapAdminWallets == null ? new ArrayList<>() : bootstrapAdminWallets;
    }
}
