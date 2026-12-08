package com.tidemall.identity.domain;

import org.springframework.data.domain.Pageable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CredentialRepository {

    Optional<Credential> findById(UUID userId);

    Optional<Credential> findByLoginName(String loginName);

    Optional<Credential> findByIdForUpdate(UUID userId);

    List<Credential> findByIds(Collection<UUID> userIds);

    boolean existsByLoginName(String loginName);

    Credential save(Credential credential);

    void flush();

    List<Credential> searchLoginNames(String keywordPattern, Pageable pageable);
}
