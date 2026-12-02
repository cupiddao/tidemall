package com.tidemall.catalog.app;

import com.tidemall.catalog.api.AttributeTemplateApi;
import com.tidemall.catalog.domain.AttributeTemplate;
import com.tidemall.catalog.domain.AttributeTemplateRepository;
import com.tidemall.catalog.domain.Category;
import com.tidemall.catalog.domain.CategoryRepository;
import com.tidemall.common.core.BizException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AttributeTemplateServiceTest {

    @Mock
    private AttributeTemplateRepository templates;

    @Mock
    private CategoryRepository categories;

    private AttributeTemplateService service;

    @BeforeEach
    void setUp() {
        service = new AttributeTemplateService(templates, categories);
    }

    @Test
    void updateCanMoveTemplateToAnotherCategory() {
        Category target = Category.create(null, null, "Books", null, 0, 1);
        AttributeTemplate template = AttributeTemplate.create(null, "Author", "TEXT", List.of(), false, 0);
        when(templates.findById(template.getId())).thenReturn(Optional.of(template));
        when(categories.findById(target.getId())).thenReturn(Optional.of(target));
        when(templates.save(any(AttributeTemplate.class))).thenAnswer(inv -> inv.getArgument(0));

        AttributeTemplateApi.AttributeTemplateView view = service.update(template.getId(),
                new AttributeTemplateApi.UpdateCommand(target.getId(), "Writer", "TEXT", List.of(), true, 2, "ACTIVE"));

        assertThat(view.categoryId()).isEqualTo(target.getId());
        assertThat(view.name()).isEqualTo("Writer");
        assertThat(view.required()).isTrue();
    }

    @Test
    void searchFiltersByCategoryStatusAndEscapedKeyword() {
        UUID categoryId = UUID.randomUUID();
        Page<AttributeTemplate> page = new PageImpl<>(List.of());
        when(templates.search(eq(categoryId), eq("ACTIVE"), eq("size\\%"), any(Pageable.class))).thenReturn(page);

        service.search(" Size% ", categoryId, "active", 1, 20);

        verify(templates).search(eq(categoryId), eq("ACTIVE"), eq("size\\%"), any(Pageable.class));
    }

    @Test
    void searchAllowsEmptyFilters() {
        when(templates.search(isNull(), isNull(), isNull(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        service.search("  ", null, null, 1, 20);

        verify(templates).search(isNull(), isNull(), isNull(), any(Pageable.class));
    }

    @Test
    void searchRejectsUnknownStatus() {
        assertThatThrownBy(() -> service.search(null, null, "DELETED", 1, 20))
                .isInstanceOf(BizException.class);
    }

    @Test
    void updateRejectsUnknownCategory() {
        UUID categoryId = UUID.randomUUID();
        AttributeTemplate template = AttributeTemplate.create(null, "Author", "TEXT", List.of(), false, 0);
        when(templates.findById(template.getId())).thenReturn(Optional.of(template));
        when(categories.findById(categoryId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(template.getId(),
                new AttributeTemplateApi.UpdateCommand(categoryId, null, null, null, null, null, null)))
                .isInstanceOf(BizException.class);
    }
}
