package com.tidemall.identity.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository {

    Optional<AppUser> findById(UUID id);

    Optional<AppUser> findByPrimaryWallet(String wallet);

    Optional<AppUser> findByInviteCode(String inviteCode);

    long countByReferrerId(UUID referrerId);

    List<AppUser> findTop50ByReferrerIdOrderByInvitedAtDesc(UUID referrerId);

    AppUser save(AppUser user);
}
