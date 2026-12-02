package com.tidemall.catalog.api;

import com.tidemall.common.core.PageResult;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public interface AttributeTemplateApi {

    List<AttributeTemplateView> list(UUID categoryId);

    PageResult<AttributeTemplateView> search(String keyword, UUID categoryId, String status, int page, int size);

    AttributeTemplateView create(CreateCommand command);

    AttributeTemplateView update(UUID id, UpdateCommand command);

    record AttributeTemplateView(UUID id, UUID categoryId, String name, String type,
                                 List<String> options, boolean required, int sort, String status) {
    }

    record CreateCommand(UUID categoryId,
                         @NotBlank @Size(max = 64) String name,
                         @NotBlank String type,
                         List<String> options,
                         Boolean required,
                         Integer sort) {
    }

    record UpdateCommand(UUID categoryId,
                         @Size(max = 64) String name,
                         String type,
                         List<String> options,
                         Boolean required,
                         Integer sort,
                         String status) {
    }
}
