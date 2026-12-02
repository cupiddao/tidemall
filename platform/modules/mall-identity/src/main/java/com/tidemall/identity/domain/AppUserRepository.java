package com.tidemall.identity.domain;

import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository {

    Optional<AppUser> findById(UUID id);

    Optional<AppUser> findByPrimaryWallet(String wallet);

    AppUser save(AppUser user);
}
