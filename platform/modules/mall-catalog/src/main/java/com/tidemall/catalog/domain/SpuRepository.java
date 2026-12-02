package com.tidemall.catalog.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SpuRepository {

    Optional<Spu> findById(UUID id);

    Spu save(Spu spu);

    Page<Spu> findByMerchantId(UUID merchantId, Pageable pageable);

    Page<Spu> findByMerchantIdAndStatus(UUID merchantId, SpuStatus status, Pageable pageable);

    Page<Spu> findByStatus(SpuStatus status, Pageable pageable);

    Page<Spu> searchPublic(UUID categoryId, String categoryPath, boolean includeDescendants, String keyword,
                           Pageable pageable);

    Page<Spu> searchForReview(UUID merchantId, UUID categoryId, String categoryPath, boolean includeDescendants,
                              String status, String keyword, Pageable pageable);

    List<Spu> findAllByIdInAndStatus(Collection<UUID> ids, SpuStatus status);

    boolean existsByCategoryId(UUID categoryId);
}
