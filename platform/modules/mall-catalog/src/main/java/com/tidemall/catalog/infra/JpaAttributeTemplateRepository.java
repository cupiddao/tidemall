package com.tidemall.catalog.infra;

import com.tidemall.catalog.domain.AttributeTemplate;
import com.tidemall.catalog.domain.AttributeTemplateRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaAttributeTemplateRepository extends JpaRepository<AttributeTemplate, UUID>, AttributeTemplateRepository {
    @Override
    Optional<AttributeTemplate> findById(UUID id);
    @Override
    List<AttributeTemplate> findByCategoryIdOrderBySortAsc(UUID categoryId);
    @Override
    List<AttributeTemplate> findAllByOrderBySortAsc();

    @Override
    @Query(value = """
            SELECT a.id, a.category_id, a.name, a.type, a.options, a.required, a.sort, a.status,
                   a.created_at, a.updated_at
              FROM catalog.attribute_template a
             WHERE (CAST(:categoryId AS uuid) IS NULL OR a.category_id = CAST(:categoryId AS uuid))
               AND (CAST(:status AS text) IS NULL OR a.status = CAST(:status AS text))
               AND (CAST(:keyword AS text) IS NULL
                    OR lower(a.name) LIKE '%' || CAST(:keyword AS text) || '%' ESCAPE '\\')
             ORDER BY a.sort ASC, a.created_at ASC
            """, countQuery = """
            SELECT count(*)
              FROM catalog.attribute_template a
             WHERE (CAST(:categoryId AS uuid) IS NULL OR a.category_id = CAST(:categoryId AS uuid))
               AND (CAST(:status AS text) IS NULL OR a.status = CAST(:status AS text))
               AND (CAST(:keyword AS text) IS NULL
                    OR lower(a.name) LIKE '%' || CAST(:keyword AS text) || '%' ESCAPE '\\')
            """, nativeQuery = true)
    Page<AttributeTemplate> search(@Param("categoryId") UUID categoryId,
                                   @Param("status") String status,
                                   @Param("keyword") String keyword,
                                   Pageable pageable);
}
