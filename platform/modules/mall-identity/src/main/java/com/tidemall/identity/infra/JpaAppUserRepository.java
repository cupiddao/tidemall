package com.tidemall.identity.infra;

import com.tidemall.identity.domain.AppUser;
import com.tidemall.identity.domain.AppUserRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaAppUserRepository extends JpaRepository<AppUser, UUID>, AppUserRepository {

    @Override
    Optional<AppUser> findByPrimaryWallet(String wallet);

    @Override
    Optional<AppUser> findByInviteCode(String inviteCode);

    @Override
    long countByReferrerId(UUID referrerId);

    @Override
    List<AppUser> findTop50ByReferrerIdOrderByInvitedAtDesc(UUID referrerId);
}
