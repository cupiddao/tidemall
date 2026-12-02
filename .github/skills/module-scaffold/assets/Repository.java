package com.tidemall.__PKG__.domain;

import java.util.Optional;
import java.util.UUID;

public interface __TYPE__Repository {

    Optional<__TYPE__> findById(UUID id);

    __TYPE__ save(__TYPE__ entity);
}
