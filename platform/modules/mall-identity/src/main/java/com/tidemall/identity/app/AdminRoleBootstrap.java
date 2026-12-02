package com.tidemall.identity.app;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.tidemall.identity.domain.InviteCodes;

import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Grants PLATFORM_ADMIN to wallets configured through {@code tidemall.auth.bootstrap-admin-wallets}.
 * Uses idempotent SQL so several BFF processes can start at the same time without racing on inserts.
 * The list is empty by default; wallet addresses are never hardcoded in migrations.
 */
@Component
public class AdminRoleBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminRoleBootstrap.class);
    private static final Pattern ADDRESS = Pattern.compile("^0x[0-9a-f]{40}$");
    private static final String UPSERT_USER = """
            INSERT INTO identity.app_user (id, primary_wallet, invite_code, status, created_at, updated_at)
            VALUES (?, ?, ?, 'ACTIVE', now(), now())
            ON CONFLICT DO NOTHING
            """;
    private static final String GRANT_ROLE = """
            INSERT INTO identity.user_role (user_id, role)
            SELECT id, 'PLATFORM_ADMIN' FROM identity.app_user WHERE primary_wallet = ?
            ON CONFLICT DO NOTHING
            """;

    private final AuthProperties authProperties;
    private final JdbcTemplate jdbc;

    public AdminRoleBootstrap(AuthProperties authProperties, JdbcTemplate jdbc) {
        this.authProperties = authProperties;
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (String raw : authProperties.getBootstrapAdminWallets()) {
            String wallet = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
            if (wallet.isEmpty()) {
                continue;
            }
            if (!ADDRESS.matcher(wallet).matches()) {
                log.warn("ignoring invalid bootstrap admin wallet: {}", wallet);
                continue;
            }
            UUID userId = UUID.randomUUID();
            jdbc.update(UPSERT_USER, userId, wallet, InviteCodes.of(userId));
            jdbc.update(GRANT_ROLE, wallet);
            log.info("granted PLATFORM_ADMIN to bootstrap wallet {}", wallet);
        }
    }
}
