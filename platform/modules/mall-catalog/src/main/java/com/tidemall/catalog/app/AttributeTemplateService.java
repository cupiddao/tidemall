package com.tidemall.catalog.app;

import com.tidemall.catalog.api.AttributeTemplateApi;
import com.tidemall.catalog.domain.AttributeTemplate;
import com.tidemall.catalog.domain.AttributeTemplateRepository;
import com.tidemall.catalog.domain.CategoryRepository;
import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.common.core.PageResult;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AttributeTemplateService implements AttributeTemplateApi {

    private static final List<String> TYPES = List.of("TEXT", "NUMBER", "SELECT", "MULTI_SELECT");
    private static final List<String> STATUSES = List.of("ACTIVE", "INACTIVE");
    private static final int MAX_PAGE_SIZE = 100;

    private final AttributeTemplateRepository templates;
    private final CategoryRepository categories;

    public AttributeTemplateService(AttributeTemplateRepository templates, CategoryRepository categories) {
        this.templates = templates;
        this.categories = categories;
    }

    @Override
    public List<AttributeTemplateView> list(UUID categoryId) {
        List<AttributeTemplate> found = categoryId == null
                ? templates.findAllByOrderBySortAsc()
                : templates.findByCategoryIdOrderBySortAsc(categoryId);
        return found.stream().map(AttributeTemplateService::toView).toList();
    }

    @Override
    public PageResult<AttributeTemplateView> search(String keyword, UUID categoryId, String status,
                                                    int page, int size) {
        if (page < 1 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "page must be >= 1 and size must be between 1 and " + MAX_PAGE_SIZE);
        }
        String normalizedStatus = status == null || status.isBlank() ? null : status.trim().toUpperCase(Locale.ROOT);
        if (normalizedStatus != null && !STATUSES.contains(normalizedStatus)) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "unsupported attribute status");
        }
        String query = keyword == null || keyword.isBlank() ? null : escapeLike(keyword.trim().toLowerCase(Locale.ROOT));
        Page<AttributeTemplate> result = templates.search(categoryId, normalizedStatus, query,
                PageRequest.of(page - 1, size));
        return new PageResult<>(result.getContent().stream().map(AttributeTemplateService::toView).toList(),
                page, size, result.getTotalElements());
    }

    @Override
    @Transactional
    public AttributeTemplateView create(CreateCommand command) {
        requireCategory(command.categoryId());
        String type = requireType(command.type());
        return toView(templates.save(AttributeTemplate.create(command.categoryId(), command.name().trim(), type,
                command.options(), Boolean.TRUE.equals(command.required()), command.sort() == null ? 0 : command.sort())));
    }

    @Override
    @Transactional
    public AttributeTemplateView update(UUID id, UpdateCommand command) {
        AttributeTemplate template = templates.findById(id)
                .orElseThrow(() -> new BizException(CommonErrorCode.NOT_FOUND, "attribute template not found"));
        requireCategory(command.categoryId());
        template.update(command.categoryId(), trimToNull(command.name()),
                command.type() == null ? null : requireType(command.type()),
                command.options(), command.required(), command.sort(), command.status());
        return toView(templates.save(template));
    }

    private void requireCategory(UUID categoryId) {
        if (categoryId != null && categories.findById(categoryId).isEmpty()) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "category not found");
        }
    }

    private static String requireType(String type) {
        String normalized = type.trim().toUpperCase(Locale.ROOT);
        if (!TYPES.contains(normalized)) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "unsupported attribute type");
        }
        return normalized;
    }

    private static AttributeTemplateView toView(AttributeTemplate template) {
        return new AttributeTemplateView(template.getId(), template.getCategoryId(), template.getName(),
                template.getType(), template.getOptions(), template.isRequired(), template.getSort(),
                template.getStatus());
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
