package com.tidemall.catalog.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CategoryRepository {

    Optional<Category> findById(UUID id);

    List<Category> findAllByOrderBySortAscNameAsc();

    boolean existsByParentIdAndNameIgnoreCase(UUID parentId, String name);

    boolean existsByParentIdAndNameIgnoreCaseAndIdNot(UUID parentId, String name, UUID id);

    boolean existsByParentId(UUID parentId);

    void delete(Category category);

    Category save(Category category);
}
