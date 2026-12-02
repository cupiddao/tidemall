package com.tidemall.app.admin.web;

import com.tidemall.catalog.api.AttributeTemplateApi;
import com.tidemall.common.core.PageResult;
import com.tidemall.common.security.RequireRole;
import com.tidemall.common.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/v1/attributes")
@RequireRole("PLATFORM_ADMIN")
public class AttributeTemplateController {

    private final AttributeTemplateApi attributeTemplateApi;

    public AttributeTemplateController(AttributeTemplateApi attributeTemplateApi) {
        this.attributeTemplateApi = attributeTemplateApi;
    }

    @GetMapping
    public ApiResponse<PageResult<AttributeTemplateApi.AttributeTemplateView>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(attributeTemplateApi.search(keyword, categoryId, status, page, size));
    }

    @PostMapping
    public ApiResponse<AttributeTemplateApi.AttributeTemplateView> create(
            @Valid @RequestBody AttributeTemplateApi.CreateCommand command) {
        return ApiResponse.ok(attributeTemplateApi.create(command));
    }

    @PutMapping("/{id}")
    public ApiResponse<AttributeTemplateApi.AttributeTemplateView> update(
            @PathVariable UUID id,
            @Valid @RequestBody AttributeTemplateApi.UpdateCommand command) {
        return ApiResponse.ok(attributeTemplateApi.update(id, command));
    }
}
