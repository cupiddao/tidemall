package com.tidemall.identity.domain;

import java.util.Optional;
import java.util.UUID;

public interface AdminMfaRepository {

    Optional<AdminMfa> findById(UUID userId);

    AdminMfa save(AdminMfa mfa);

    void flush();

    void delete(AdminMfa mfa);
}
