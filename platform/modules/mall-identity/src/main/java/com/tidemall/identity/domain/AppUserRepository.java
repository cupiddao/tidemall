package com.tidemall.identity.domain;

import org.springframework.data.domain.Pageable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository {

    Optional<AppUser> findById(UUID id);

    List<AppUser> findByIds(Collection<UUID> ids);

    Optional<AppUser> findByPrimaryWallet(String wallet);

    Optional<AppUser> findByUserNo(long userNo);

    Optional<AppUser> findByInviteCode(String inviteCode);

    long countByReferrerId(UUID referrerId);

    List<AppUser> findTop50ByReferrerIdOrderByInvitedAtDesc(UUID referrerId);

    List<AppUser> search(String keywordPattern, Pageable pageable);

    List<UUID> findTeamMemberIds(UUID userId);

    List<AppUser> findByRoleIn(Collection<String> roles);

    AppUser save(AppUser user);

    void flush();
}
