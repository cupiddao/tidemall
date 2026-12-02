package com.tidemall.identity.infra;

import com.tidemall.identity.domain.Credential;
import com.tidemall.identity.domain.CredentialRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaCredentialRepository extends JpaRepository<Credential, UUID>, CredentialRepository {

    @Override
    Optional<Credential> findById(UUID userId);

    @Override
    Optional<Credential> findByLoginName(String loginName);

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Credential c where c.userId = :userId")
    Optional<Credential> findByIdForUpdate(@Param("userId") UUID userId);

    @Override
    @Query("select c from Credential c where c.userId in :ids")
    List<Credential> findByIds(@Param("ids") Collection<UUID> userIds);

    @Override
    boolean existsByLoginName(String loginName);

    @Override
    @Query("select c from Credential c where c.loginName like :keyword")
    List<Credential> searchLoginNames(@Param("keyword") String keywordPattern, Pageable pageable);

    @Override
    Credential save(Credential credential);
}
