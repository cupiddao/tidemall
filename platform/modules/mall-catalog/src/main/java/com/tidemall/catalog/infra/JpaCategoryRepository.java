package com.tidemall.catalog.infra;

import com.tidemall.catalog.domain.Category;
import com.tidemall.catalog.domain.CategoryRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface JpaCategoryRepository extends JpaRepository<Category, UUID>, CategoryRepository {

    @Override
    List<Category> findAllByOrderBySortAscNameAsc();

    @Override
    boolean existsByParentIdAndNameIgnoreCase(UUID parentId, String name);

    @Override
    boolean existsByParentIdAndNameIgnoreCaseAndIdNot(UUID parentId, String name, UUID id);

    @Override
    boolean existsByParentId(UUID parentId);
}
