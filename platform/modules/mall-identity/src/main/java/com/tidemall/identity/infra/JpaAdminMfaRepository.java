package com.tidemall.identity.infra;

import com.tidemall.identity.domain.AdminMfa;
import com.tidemall.identity.domain.AdminMfaRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface JpaAdminMfaRepository extends JpaRepository<AdminMfa, UUID>, AdminMfaRepository {
}
