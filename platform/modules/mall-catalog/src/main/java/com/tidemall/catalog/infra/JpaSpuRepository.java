package com.tidemall.catalog.infra;

import com.tidemall.catalog.domain.Spu;
import com.tidemall.catalog.domain.SpuRepository;
import com.tidemall.catalog.domain.SpuStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface JpaSpuRepository extends JpaRepository<Spu, UUID>, SpuRepository {

    @Override
    Page<Spu> findByMerchantId(UUID merchantId, Pageable pageable);

    @Override
    Page<Spu> findByMerchantIdAndStatus(UUID merchantId, SpuStatus status, Pageable pageable);

    @Override
    Page<Spu> findByStatus(SpuStatus status, Pageable pageable);

    @Override
    @Query(value = """
            SELECT s.id, s.merchant_id, s.category_id, s.title, s.subtitle, s.description,
                   s.cover_url, s.status, s.attrs, s.reject_reason, s.version,
                   s.created_at, s.updated_at
              FROM catalog.spu s
              JOIN catalog.category c ON c.id = s.category_id
             WHERE s.status = 'ON_SALE'
               AND (CAST(:categoryId AS uuid) IS NULL
                    OR s.category_id = CAST(:categoryId AS uuid)
                    OR (CAST(:includeDescendants AS boolean)
                        AND c.path LIKE (CAST(:categoryPath AS text) || '/%')))
               AND (CAST(:keyword AS text) IS NULL
                    OR s.search_tsv @@ plainto_tsquery('simple', CAST(:keyword AS text))
                    OR lower(s.title) LIKE '%' || lower(CAST(:keyword AS text)) || '%' ESCAPE '\\'
                    OR lower(coalesce(s.subtitle, '')) LIKE '%' || lower(CAST(:keyword AS text)) || '%' ESCAPE '\\')
             ORDER BY s.created_at DESC
            """, countQuery = """
            SELECT count(*)
              FROM catalog.spu s
              JOIN catalog.category c ON c.id = s.category_id
             WHERE s.status = 'ON_SALE'
               AND (CAST(:categoryId AS uuid) IS NULL
                    OR s.category_id = CAST(:categoryId AS uuid)
                    OR (CAST(:includeDescendants AS boolean)
                        AND c.path LIKE (CAST(:categoryPath AS text) || '/%')))
               AND (CAST(:keyword AS text) IS NULL
                    OR s.search_tsv @@ plainto_tsquery('simple', CAST(:keyword AS text))
                    OR lower(s.title) LIKE '%' || lower(CAST(:keyword AS text)) || '%' ESCAPE '\\'
                    OR lower(coalesce(s.subtitle, '')) LIKE '%' || lower(CAST(:keyword AS text)) || '%' ESCAPE '\\')
            """, nativeQuery = true)
    Page<Spu> searchPublic(@Param("categoryId") UUID categoryId,
                           @Param("categoryPath") String categoryPath,
                           @Param("includeDescendants") boolean includeDescendants,
                           @Param("keyword") String keyword,
                           Pageable pageable);

    @Override
    @Query(value = """
            SELECT s.id, s.merchant_id, s.category_id, s.title, s.subtitle, s.description,
                   s.cover_url, s.status, s.attrs, s.reject_reason, s.version,
                   s.created_at, s.updated_at
              FROM catalog.spu s
              JOIN catalog.category c ON c.id = s.category_id
             WHERE (CAST(:status AS text) IS NULL OR s.status = CAST(:status AS text))
               AND (CAST(:merchantId AS uuid) IS NULL OR s.merchant_id = CAST(:merchantId AS uuid))
               AND (CAST(:categoryId AS uuid) IS NULL
                    OR s.category_id = CAST(:categoryId AS uuid)
                    OR (CAST(:includeDescendants AS boolean)
                        AND c.path LIKE (CAST(:categoryPath AS text) || '/%')))
               AND (CAST(:keyword AS text) IS NULL
                    OR lower(s.title) LIKE '%' || CAST(:keyword AS text) || '%' ESCAPE '\\'
                    OR lower(coalesce(s.subtitle, '')) LIKE '%' || CAST(:keyword AS text) || '%' ESCAPE '\\')
             ORDER BY s.created_at DESC
            """, countQuery = """
            SELECT count(*)
              FROM catalog.spu s
              JOIN catalog.category c ON c.id = s.category_id
             WHERE (CAST(:status AS text) IS NULL OR s.status = CAST(:status AS text))
               AND (CAST(:merchantId AS uuid) IS NULL OR s.merchant_id = CAST(:merchantId AS uuid))
               AND (CAST(:categoryId AS uuid) IS NULL
                    OR s.category_id = CAST(:categoryId AS uuid)
                    OR (CAST(:includeDescendants AS boolean)
                        AND c.path LIKE (CAST(:categoryPath AS text) || '/%')))
               AND (CAST(:keyword AS text) IS NULL
                    OR lower(s.title) LIKE '%' || CAST(:keyword AS text) || '%' ESCAPE '\\'
                    OR lower(coalesce(s.subtitle, '')) LIKE '%' || CAST(:keyword AS text) || '%' ESCAPE '\\')
            """, nativeQuery = true)
    Page<Spu> searchForReview(@Param("merchantId") UUID merchantId,
                              @Param("categoryId") UUID categoryId,
                              @Param("categoryPath") String categoryPath,
                              @Param("includeDescendants") boolean includeDescendants,
                              @Param("status") String status,
                              @Param("keyword") String keyword,
                              Pageable pageable);

    @Override
    List<Spu> findAllByIdInAndStatus(Collection<UUID> ids, SpuStatus status);

    @Override
    boolean existsByCategoryId(UUID categoryId);
}
