package com.tidemall.catalog.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AttributeTemplateRepository {
    AttributeTemplate save(AttributeTemplate template);
    Optional<AttributeTemplate> findById(UUID id);
    List<AttributeTemplate> findByCategoryIdOrderBySortAsc(UUID categoryId);
    List<AttributeTemplate> findAllByOrderBySortAsc();
    Page<AttributeTemplate> search(UUID categoryId, String status, String keyword, Pageable pageable);
}
