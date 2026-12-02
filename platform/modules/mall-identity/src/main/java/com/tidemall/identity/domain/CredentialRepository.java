package com.tidemall.identity.domain;

import java.util.Optional;
import java.util.UUID;

public interface CredentialRepository {

    Optional<Credential> findByLoginName(String loginName);

    Optional<Credential> findByIdForUpdate(UUID userId);

    boolean existsByLoginName(String loginName);

    Credential save(Credential credential);
}
