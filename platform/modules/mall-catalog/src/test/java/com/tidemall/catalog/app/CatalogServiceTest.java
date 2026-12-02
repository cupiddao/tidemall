package com.tidemall.catalog.app;

import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.catalog.api.CatalogErrorCode;
import com.tidemall.catalog.domain.Category;
import com.tidemall.catalog.domain.CategoryRepository;
import com.tidemall.catalog.domain.CategoryStatus;
import com.tidemall.catalog.domain.Sku;
import com.tidemall.catalog.domain.SkuRepository;
import com.tidemall.catalog.domain.Spu;
import com.tidemall.catalog.domain.SpuRepository;
import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.common.core.PageResult;
import com.tidemall.inventory.api.InventoryApi;
import com.tidemall.merchant.api.MerchantApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogServiceTest {

    @Mock
    private CategoryRepository categories;

    @Mock
    private SpuRepository spus;

    @Mock
    private SkuRepository skus;

    @Mock
    private MerchantApi merchantApi;

    @Mock
    private InventoryApi inventoryApi;

    private CatalogService service;

    @BeforeEach
    void setUp() {
        service = new CatalogService(categories, spus, skus, merchantApi, inventoryApi);
    }

    @Test
    void createProductStartsDraftAndInitializesStock() {
        UUID merchantId = UUID.randomUUID();
        Category category = Category.create(null, null, "Phones", null, 0, 1);
        when(categories.findById(category.getId())).thenReturn(Optional.of(category));
        when(spus.save(any(Spu.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(skus.save(any(Sku.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(inventoryApi.getMany(anyList())).thenReturn(Map.of());

        CatalogApi.ProductView view = service.createProduct(command(merchantId, category.getId()));

        assertThat(view.status()).isEqualTo("DRAFT");
        assertThat(view.skus()).hasSize(1);
        assertThat(view.skus().getFirst().priceMinor()).isEqualTo(10_000_000L);
        verify(merchantApi).requireActive(merchantId);
        verify(inventoryApi).initialize(any(), eq(5));
    }

    @Test
    void submitRequiresAtLeastOneActiveSku() {
        UUID merchantId = UUID.randomUUID();
        Spu spu = Spu.draft(merchantId, UUID.randomUUID(), "iPhone", null, null, null, Map.of());
        when(spus.findById(spu.getId())).thenReturn(Optional.of(spu));
        when(skus.findBySpuId(spu.getId())).thenReturn(List.of());

        assertThatThrownBy(() -> service.submitForReview(spu.getId(), merchantId))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CatalogErrorCode.SPU_SKU_REQUIRED);
    }

    @Test
    void publicDetailHidesNonOnSaleProducts() {
        Spu spu = Spu.draft(UUID.randomUUID(), UUID.randomUUID(), "iPhone", null, null, null, Map.of());
        when(spus.findById(spu.getId())).thenReturn(Optional.of(spu));

        assertThatThrownBy(() -> service.getPublicProduct(spu.getId()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CatalogErrorCode.SPU_NOT_FOUND);
    }

    @Test
    void searchEscapesLikeWildcards() {
        when(spus.searchPublic(isNull(), isNull(), eq(false), eq("100\\%"), any(Pageable.class)))
                .thenReturn(emptyPage());

        service.searchPublic(" 100% ", null, 1, 20);

        verify(spus).searchPublic(isNull(), isNull(), eq(false), eq("100\\%"), any(Pageable.class));
        verifyNoInteractions(categories);
    }

    @Test
    void publicSearchMatchesWholeSubtreeByDefault() {
        Category parent = Category.create(null, null, "Digital", null, 0, 1);
        Category child = Category.create(parent.getId(), parent.getPath(), "Phones", null, 0, 2);
        when(categories.findById(child.getId())).thenReturn(Optional.of(child));
        when(spus.searchPublic(eq(child.getId()), eq(child.getPath()), eq(true), isNull(), any(Pageable.class)))
                .thenReturn(emptyPage());

        PageResult<CatalogApi.ProductSummary> result = service.searchPublic(null, child.getId(), 1, 20);

        assertThat(result.items()).isEmpty();
        assertThat(result.total()).isZero();
        verify(spus).searchPublic(eq(child.getId()), eq(child.getPath()), eq(true), isNull(), any(Pageable.class));
    }

    @Test
    void publicSearchOnParentCategoryUsesParentPathForDescendants() {
        Category parent = Category.create(null, null, "Digital", null, 0, 1);
        Category child = Category.create(parent.getId(), parent.getPath(), "Phones", null, 0, 2);
        assertThat(child.getPath()).startsWith(parent.getPath() + "/");
        when(categories.findById(parent.getId())).thenReturn(Optional.of(parent));
        when(spus.searchPublic(eq(parent.getId()), eq(parent.getPath()), eq(true), eq("iphone"), any(Pageable.class)))
                .thenReturn(emptyPage());

        service.searchPublic("iPhone", parent.getId(), 1, 20);

        verify(spus).searchPublic(eq(parent.getId()), eq(parent.getPath()), eq(true), eq("iphone"),
                any(Pageable.class));
    }

    @Test
    void publicSearchCanDisableDescendantLookup() {
        Category category = Category.create(null, null, "Digital", null, 0, 1);
        when(categories.findById(category.getId())).thenReturn(Optional.of(category));
        when(spus.searchPublic(eq(category.getId()), isNull(), eq(false), isNull(), any(Pageable.class)))
                .thenReturn(emptyPage());

        service.searchPublic(null, category.getId(), false, 1, 20);

        verify(spus).searchPublic(eq(category.getId()), isNull(), eq(false), isNull(), any(Pageable.class));
    }

    @Test
    void publicSearchRejectsUnknownCategory() {
        UUID categoryId = UUID.randomUUID();
        when(categories.findById(categoryId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.searchPublic(null, categoryId, 1, 20))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CatalogErrorCode.CATEGORY_NOT_FOUND);
        verifyNoInteractions(spus);
    }

    @Test
    void publicSearchRejectsDisabledCategory() {
        Category category = Category.create(null, null, "Digital", null, 0, 1);
        category.update(null, null, null, CategoryStatus.DISABLED);
        when(categories.findById(category.getId())).thenReturn(Optional.of(category));

        assertThatThrownBy(() -> service.searchPublic(null, category.getId(), 1, 20))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CatalogErrorCode.CATEGORY_INACTIVE);
        verifyNoInteractions(spus);
    }

    @Test
    void reviewSearchNormalizesFiltersAndKeyword() {
        UUID merchantId = UUID.randomUUID();
        Category category = Category.create(null, null, "Phones", null, 0, 1);
        when(categories.findById(category.getId())).thenReturn(Optional.of(category));
        when(spus.searchForReview(eq(merchantId), eq(category.getId()), eq(category.getPath()), eq(true),
                eq("PENDING"), eq("iphone\\%"), any(Pageable.class))).thenReturn(emptyPage());

        service.searchForReview(" iPhone% ", merchantId, category.getId(), "pending", 1, 20);

        verify(spus).searchForReview(eq(merchantId), eq(category.getId()), eq(category.getPath()), eq(true),
                eq("PENDING"), eq("iphone\\%"), any(Pageable.class));
    }

    @Test
    void reviewSearchCanDisableDescendantLookup() {
        UUID merchantId = UUID.randomUUID();
        Category category = Category.create(null, null, "Phones", null, 0, 1);
        when(categories.findById(category.getId())).thenReturn(Optional.of(category));
        when(spus.searchForReview(eq(merchantId), eq(category.getId()), isNull(), eq(false), isNull(), isNull(),
                any(Pageable.class))).thenReturn(emptyPage());

        service.searchForReview(null, merchantId, category.getId(), null, false, 1, 20);

        verify(spus).searchForReview(eq(merchantId), eq(category.getId()), isNull(), eq(false), isNull(), isNull(),
                any(Pageable.class));
    }

    @Test
    void reviewSearchToleratesUnknownCategory() {
        UUID categoryId = UUID.randomUUID();
        when(categories.findById(categoryId)).thenReturn(Optional.empty());
        when(spus.searchForReview(isNull(), eq(categoryId), isNull(), eq(false), isNull(), isNull(),
                any(Pageable.class))).thenReturn(emptyPage());

        PageResult<CatalogApi.ProductSummary> result = service.searchForReview(null, null, categoryId, null, 1, 20);

        assertThat(result.items()).isEmpty();
        verify(spus).searchForReview(isNull(), eq(categoryId), isNull(), eq(false), isNull(), isNull(),
                any(Pageable.class));
    }

    @Test
    void reviewSearchAllowsEmptyFilters() {
        when(spus.searchForReview(isNull(), isNull(), isNull(), eq(false), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(emptyPage());

        service.searchForReview("  ", null, null, null, 1, 20);

        verify(spus).searchForReview(isNull(), isNull(), isNull(), eq(false), isNull(), isNull(),
                any(Pageable.class));
    }

    @Test
    void pagingIsValidated() {
        assertThatThrownBy(() -> service.searchPublic(null, null, 0, 20))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> service.searchPublic(null, null, 1, 101))
                .isInstanceOf(BizException.class);
    }

    @Test
    void updateProductRejectsForeignMerchant() {
        Spu spu = Spu.draft(UUID.randomUUID(), UUID.randomUUID(), "iPhone", null, null, null, Map.of());
        when(spus.findById(spu.getId())).thenReturn(Optional.of(spu));

        assertThatThrownBy(() -> service.updateProduct(spu.getId(), UUID.randomUUID(),
                new CatalogApi.UpdateProductCommand(null, "new", null, null, null, null, null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CatalogErrorCode.SPU_SCOPE_DENIED);
    }

    @Test
    void skuOwnershipIsChecked() {
        UUID merchantId = UUID.randomUUID();
        Spu spu = Spu.draft(merchantId, UUID.randomUUID(), "iPhone", null, null, null, Map.of());
        Sku sku = Sku.create(spu.getId(), "SKU-1", "128G", Map.of(), null, 100, null);
        when(skus.findById(sku.getId())).thenReturn(Optional.of(sku));
        when(spus.findById(spu.getId())).thenReturn(Optional.of(spu));

        service.requireSkuOwnership(sku.getId(), merchantId);

        assertThatThrownBy(() -> service.requireSkuOwnership(sku.getId(), UUID.randomUUID()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CatalogErrorCode.SPU_SCOPE_DENIED);
    }

    private static CatalogApi.CreateProductCommand command(UUID merchantId, UUID categoryId) {
        CatalogApi.SkuInput sku = new CatalogApi.SkuInput(null, "SKU-1", "128G", Map.of(),
                null, 10_000_000L, 12_000_000L, 5);
        return new CatalogApi.CreateProductCommand(merchantId, categoryId, "iPhone 16", "128G",
                "desc", null, Map.of("brand", "Apple"), List.of(sku));
    }

    private static Page<Spu> emptyPage() {
        return new PageImpl<>(List.of());
    }
    @Test
    void deleteCategoryRemovesEmptyLeaf() {
        Category category = Category.create(null, null, "Phones", null, 0, 1);
        when(categories.findById(category.getId())).thenReturn(Optional.of(category));
        when(categories.existsByParentId(category.getId())).thenReturn(false);
        when(spus.existsByCategoryId(category.getId())).thenReturn(false);

        service.deleteCategory(category.getId());

        verify(categories).delete(category);
    }

    @Test
    void deleteCategoryRejectsCategoryWithChildren() {
        Category category = Category.create(null, null, "Phones", null, 0, 1);
        when(categories.findById(category.getId())).thenReturn(Optional.of(category));
        when(categories.existsByParentId(category.getId())).thenReturn(true);

        assertThatThrownBy(() -> service.deleteCategory(category.getId()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CatalogErrorCode.CATEGORY_HAS_CHILDREN);
    }

    @Test
    void deleteCategoryRejectsCategoryUsedByProducts() {
        Category category = Category.create(null, null, "Phones", null, 0, 1);
        when(categories.findById(category.getId())).thenReturn(Optional.of(category));
        when(categories.existsByParentId(category.getId())).thenReturn(false);
        when(spus.existsByCategoryId(category.getId())).thenReturn(true);

        assertThatThrownBy(() -> service.deleteCategory(category.getId()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CatalogErrorCode.CATEGORY_IN_USE);
    }

    @Test
    void createProductRejectsMissingCategory() {
        UUID merchantId = UUID.randomUUID();

        assertThatThrownBy(() -> service.createProduct(command(merchantId, null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CommonErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(spus);
    }

    @Test
    void createProductRejectsUnknownCategory() {
        UUID merchantId = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();
        when(categories.findById(categoryId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createProduct(command(merchantId, categoryId)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CatalogErrorCode.CATEGORY_NOT_FOUND);
        verifyNoInteractions(spus);
    }

    @Test
    void createProductRejectsDisabledCategory() {
        UUID merchantId = UUID.randomUUID();
        Category category = Category.create(null, null, "Phones", null, 0, 1);
        category.update(null, null, null, CategoryStatus.DISABLED);
        when(categories.findById(category.getId())).thenReturn(Optional.of(category));

        assertThatThrownBy(() -> service.createProduct(command(merchantId, category.getId())))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CatalogErrorCode.CATEGORY_INACTIVE);
        verifyNoInteractions(spus);
    }

    @Test
    void createProductRejectsNonLeafCategory() {
        UUID merchantId = UUID.randomUUID();
        Category parent = Category.create(null, null, "Digital", null, 0, 1);
        when(categories.findById(parent.getId())).thenReturn(Optional.of(parent));
        when(categories.existsByParentId(parent.getId())).thenReturn(true);

        assertThatThrownBy(() -> service.createProduct(command(merchantId, parent.getId())))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CatalogErrorCode.CATEGORY_NOT_LEAF);
        verify(spus, never()).save(any(Spu.class));
    }

    @Test
    void createProductAcceptsLeafCategoryWithoutChildren() {
        UUID merchantId = UUID.randomUUID();
        Category leaf = Category.create(null, null, "Phones", null, 0, 1);
        when(categories.findById(leaf.getId())).thenReturn(Optional.of(leaf));
        when(categories.existsByParentId(leaf.getId())).thenReturn(false);
        when(spus.save(any(Spu.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(skus.save(any(Sku.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CatalogApi.ProductView view = service.createProduct(command(merchantId, leaf.getId()));

        assertThat(view.categoryId()).isEqualTo(leaf.getId());
        verify(inventoryApi).initialize(any(), eq(5));
    }

    @Test
    void updateProductRejectsNonLeafCategory() {
        UUID merchantId = UUID.randomUUID();
        Category parent = Category.create(null, null, "Digital", null, 0, 1);
        Spu spu = Spu.draft(merchantId, UUID.randomUUID(), "iPhone", null, null, null, Map.of());
        UUID originalCategoryId = spu.getCategoryId();
        when(spus.findById(spu.getId())).thenReturn(Optional.of(spu));
        when(categories.findById(parent.getId())).thenReturn(Optional.of(parent));
        when(categories.existsByParentId(parent.getId())).thenReturn(true);

        assertThatThrownBy(() -> service.updateProduct(spu.getId(), merchantId,
                new CatalogApi.UpdateProductCommand(parent.getId(), "new title", null, null, null, null, null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CatalogErrorCode.CATEGORY_NOT_LEAF);
        assertThat(spu.getCategoryId()).isEqualTo(originalCategoryId);
        assertThat(spu.getTitle()).isEqualTo("iPhone");
    }

    @Test
    void updateProductAcceptsLeafCategory() {
        UUID merchantId = UUID.randomUUID();
        Category parent = Category.create(null, null, "Digital", null, 0, 1);
        Category leaf = Category.create(parent.getId(), parent.getPath(), "Phones", null, 0, 2);
        Spu spu = Spu.draft(merchantId, UUID.randomUUID(), "iPhone", null, null, null, Map.of());
        when(spus.findById(spu.getId())).thenReturn(Optional.of(spu));
        when(categories.findById(leaf.getId())).thenReturn(Optional.of(leaf));
        when(categories.existsByParentId(leaf.getId())).thenReturn(false);
        when(skus.findBySpuId(spu.getId())).thenReturn(List.of());

        CatalogApi.ProductView view = service.updateProduct(spu.getId(), merchantId,
                new CatalogApi.UpdateProductCommand(leaf.getId(), null, null, null, null, null, null));

        assertThat(view.categoryId()).isEqualTo(leaf.getId());
    }

}
