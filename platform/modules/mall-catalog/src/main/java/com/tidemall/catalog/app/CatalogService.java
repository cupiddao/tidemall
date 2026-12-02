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
import com.tidemall.catalog.domain.SpuStatus;
import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.common.core.PageResult;
import com.tidemall.inventory.api.InventoryApi;
import com.tidemall.merchant.api.MerchantApi;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class CatalogService implements CatalogApi {

    private static final int MAX_PAGE_SIZE = 100;

    private final CategoryRepository categories;
    private final SpuRepository spus;
    private final SkuRepository skus;
    private final MerchantApi merchantApi;
    private final InventoryApi inventoryApi;

    public CatalogService(CategoryRepository categories, SpuRepository spus, SkuRepository skus,
                          MerchantApi merchantApi, InventoryApi inventoryApi) {
        this.categories = categories;
        this.spus = spus;
        this.skus = skus;
        this.merchantApi = merchantApi;
        this.inventoryApi = inventoryApi;
    }

    @Override
    @Transactional
    public CategoryNode createCategory(CreateCategoryCommand command) {
        if (command == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "request body is required");
        }
        String name = requireText(command.name(), "name", 64);
        Category parent = null;
        if (command.parentId() != null) {
            parent = requireCategory(command.parentId());
            if (!parent.isActive()) {
                throw new BizException(CatalogErrorCode.CATEGORY_INACTIVE, "parent category is disabled");
            }
        }
        int level = parent == null ? 1 : parent.getLevel() + 1;
        if (categories.existsByParentIdAndNameIgnoreCase(parent == null ? null : parent.getId(), name)) {
            throw new BizException(CatalogErrorCode.CATEGORY_NAME_DUPLICATED,
                    "category name already exists under the same parent");
        }
        Category category = Category.create(
                parent == null ? null : parent.getId(),
                parent == null ? null : parent.getPath(),
                name,
                trimToNull(command.iconUrl()),
                command.sort() == null ? 0 : command.sort(),
                level);
        return toNode(categories.save(category), List.of());
    }

    @Override
    @Transactional
    public CategoryNode updateCategory(UUID categoryId, UpdateCategoryCommand command) {
        if (command == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "request body is required");
        }
        Category category = requireCategory(categoryId);
        String name = command.name() == null ? null : requireText(command.name(), "name", 64);
        if (name != null && categories.existsByParentIdAndNameIgnoreCaseAndIdNot(
                category.getParentId(), name, category.getId())) {
            throw new BizException(CatalogErrorCode.CATEGORY_NAME_DUPLICATED,
                    "category name already exists under the same parent");
        }
        category.update(name, trimToNull(command.iconUrl()), command.sort(), parseCategoryStatus(command.status()));
        return toNode(category, List.of());
    }

    @Override
    @Transactional
    public void deleteCategory(UUID categoryId) {
        Category category = requireCategory(categoryId);
        if (categories.existsByParentId(categoryId)) {
            throw new BizException(CatalogErrorCode.CATEGORY_HAS_CHILDREN,
                    "category still has child categories");
        }
        if (spus.existsByCategoryId(categoryId)) {
            throw new BizException(CatalogErrorCode.CATEGORY_IN_USE,
                    "category is still used by products");
        }
        categories.delete(category);
    }

    @Override
    public List<CategoryNode> categoryTree(boolean activeOnly) {
        return buildTree(categories.findAllByOrderBySortAscNameAsc(), activeOnly);
    }

    @Override
    public List<CategoryNode> publicCategoryTree() {
        return categoryTree(true);
    }

    @Override
    @Transactional
    public ProductView createProduct(CreateProductCommand command) {
        if (command == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "request body is required");
        }
        if (command.merchantId() == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "merchantId is required");
        }
        merchantApi.requireActive(command.merchantId());
        Category category = requireLeafActiveCategory(command.categoryId());
        String title = requireText(command.title(), "title", 120);
        List<SkuInput> inputs = requireSkuInputs(command.skus());

        Spu spu = Spu.draft(command.merchantId(), category.getId(), title,
                trimToNull(command.subtitle()), trimToNull(command.description()),
                trimToNull(command.coverUrl()), command.attrs());
        Spu saved = spus.save(spu);

        List<Sku> created = new ArrayList<>();
        for (SkuInput input : inputs) {
            Sku sku = createSku(saved.getId(), input);
            created.add(skus.save(sku));
            inventoryApi.initialize(sku.getId(), input.initialStock() == null ? 0 : input.initialStock());
        }
        return toView(saved, created);
    }

    @Override
    @Transactional
    public ProductView updateProduct(UUID spuId, UUID merchantId, UpdateProductCommand command) {
        if (command == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "request body is required");
        }
        Spu spu = requireOwnedSpu(spuId, merchantId);
        merchantApi.requireActive(merchantId);
        spu.requireEditable();
        UUID categoryId = command.categoryId() == null ? null : requireLeafActiveCategory(command.categoryId()).getId();
        String title = command.title() == null ? null : requireText(command.title(), "title", 120);
        spu.update(categoryId, title, trimToNull(command.subtitle()), trimToNull(command.description()),
                trimToNull(command.coverUrl()), command.attrs());
        if (command.skus() != null) {
            applySkus(spu.getId(), requireSkuInputs(command.skus()));
        }
        return toView(spu, skus.findBySpuId(spu.getId()));
    }

    @Override
    public ProductView getForMerchant(UUID spuId, UUID merchantId) {
        Spu spu = requireOwnedSpu(spuId, merchantId);
        return toView(spu, skus.findBySpuId(spuId));
    }

    @Override
    public PageResult<ProductSummary> listForMerchant(UUID merchantId, String status, int page, int size) {
        if (merchantId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "merchantId is required");
        }
        validatePaging(page, size);
        SpuStatus filter = parseSpuStatus(status);
        PageRequest pageable = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Spu> result = filter == null
                ? spus.findByMerchantId(merchantId, pageable)
                : spus.findByMerchantIdAndStatus(merchantId, filter, pageable);
        return toPage(result, page, size);
    }

    @Override
    @Transactional
    public ProductView submitForReview(UUID spuId, UUID merchantId) {
        Spu spu = requireOwnedSpu(spuId, merchantId);
        merchantApi.requireActive(merchantId);
        if (skus.findBySpuId(spuId).stream().noneMatch(Sku::isActive)) {
            throw new BizException(CatalogErrorCode.SPU_SKU_REQUIRED, "product must have at least one active sku");
        }
        spu.submitForReview();
        return toView(spu, skus.findBySpuId(spuId));
    }

    @Override
    @Transactional
    public ProductView takeOffSale(UUID spuId, UUID merchantId) {
        Spu spu = requireOwnedSpu(spuId, merchantId);
        merchantApi.requireActive(merchantId);
        spu.takeOffSale();
        return toView(spu, skus.findBySpuId(spuId));
    }

    @Override
    public PageResult<ProductSummary> listForReview(String status, int page, int size) {
        validatePaging(page, size);
        SpuStatus filter = status == null || status.isBlank() ? SpuStatus.PENDING : parseSpuStatus(status);
        Page<Spu> result = spus.findByStatus(filter,
                PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return toPage(result, page, size);
    }

    @Override
    public PageResult<ProductSummary> searchForReview(String keyword, UUID merchantId, UUID categoryId,
                                                      String status, boolean includeDescendants,
                                                      int page, int size) {
        validatePaging(page, size);
        SpuStatus filter = parseSpuStatus(status);
        String normalizedKeyword = normalizeKeyword(keyword);
        // 审核检索允许按已删除/停用类目筛选历史商品，因此不做 ACTIVE 校验；类目不存在时退化为精确匹配（结果为空）。
        Category category = categoryId == null ? null : categories.findById(categoryId).orElse(null);
        Page<Spu> result = spus.searchForReview(merchantId, categoryId, categoryPath(category, includeDescendants),
                includeDescendants && category != null, filter == null ? null : filter.name(), normalizedKeyword,
                PageRequest.of(page - 1, size));
        return toPage(result, page, size);
    }

    @Override
    @Transactional
    public ProductView approveProduct(UUID spuId, UUID reviewerId) {
        Spu spu = requireSpu(spuId);
        spu.approve();
        return toView(spu, skus.findBySpuId(spuId));
    }

    @Override
    @Transactional
    public ProductView rejectProduct(UUID spuId, UUID reviewerId, String reason) {
        String note = requireText(reason, "reason", 500);
        Spu spu = requireSpu(spuId);
        spu.reject(note);
        return toView(spu, skus.findBySpuId(spuId));
    }

    @Override
    public PageResult<ProductSummary> searchPublic(String keyword, UUID categoryId, boolean includeDescendants,
                                                   int page, int size) {
        validatePaging(page, size);
        String normalizedKeyword = normalizeKeyword(keyword);
        Category category = categoryId == null ? null : requireActiveCategory(categoryId);
        Page<Spu> result = spus.searchPublic(category == null ? null : category.getId(),
                categoryPath(category, includeDescendants), includeDescendants && category != null,
                normalizedKeyword, PageRequest.of(page - 1, size));
        return toPage(result, page, size);
    }

    @Override
    public List<ProductSummary> getPublicProducts(List<UUID> spuIds) {
        if (spuIds == null || spuIds.isEmpty()) {
            return List.of();
        }
        List<Spu> found = spus.findAllByIdInAndStatus(spuIds, SpuStatus.ON_SALE);
        if (found.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<Sku>> skusBySpu = skus.findBySpuIdIn(found.stream().map(Spu::getId).toList()).stream()
                .collect(Collectors.groupingBy(Sku::getSpuId));
        Map<UUID, Spu> byId = found.stream().collect(Collectors.toMap(Spu::getId, spu -> spu));
        return spuIds.stream()
                .map(byId::get)
                .filter(spu -> spu != null)
                .map(spu -> toSummary(spu, skusBySpu.getOrDefault(spu.getId(), List.of())))
                .toList();
    }

    @Override
    public ProductDetail getPublicProduct(UUID spuId) {
        Spu spu = requireSpu(spuId);
        if (spu.getStatus() != SpuStatus.ON_SALE) {
            throw new BizException(CatalogErrorCode.SPU_NOT_FOUND, "product not found");
        }
        List<Sku> activeSkus = skus.findBySpuId(spuId).stream().filter(Sku::isActive).toList();
        String merchantName = merchantApi.get(spu.getMerchantId()).name();
        return new ProductDetail(spu.getId(), spu.getMerchantId(), merchantName, spu.getCategoryId(),
                spu.getTitle(), spu.getSubtitle(), spu.getDescription(), spu.getCoverUrl(),
                spu.getAttrs(), toSkuViews(activeSkus), spu.getCreatedAt());
    }

    @Override
    public UUID categoryId(UUID spuId) {
        return requireSpu(spuId).getCategoryId();
    }

    @Override
    public void requireSkuOwnership(UUID skuId, UUID merchantId) {
        if (skuId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "skuId is required");
        }
        if (merchantId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "merchantId is required");
        }
        Sku sku = skus.findById(skuId)
                .orElseThrow(() -> new BizException(CatalogErrorCode.SKU_NOT_FOUND, "sku not found"));
        Spu spu = requireSpu(sku.getSpuId());
        if (!merchantId.equals(spu.getMerchantId())) {
            throw new BizException(CatalogErrorCode.SPU_SCOPE_DENIED, "sku does not belong to this merchant");
        }
    }

    @Override
    public SkuSnapshot getSkuSnapshot(UUID skuId) {
        if (skuId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "skuId is required");
        }
        return findSkuSnapshot(skuId)
                .orElseThrow(() -> new BizException(CatalogErrorCode.SKU_NOT_FOUND, "sku not found"));
    }

    @Override
    public Optional<SkuSnapshot> findSkuSnapshot(UUID skuId) {
        if (skuId == null) {
            return Optional.empty();
        }
        return skus.findById(skuId)
                .flatMap(sku -> spus.findById(sku.getSpuId())
                        .map(spu -> toSnapshot(sku, spu)));
    }

    private static SkuSnapshot toSnapshot(Sku sku, Spu spu) {
        return new SkuSnapshot(sku.getId(), spu.getId(), spu.getMerchantId(), spu.getTitle(), sku.getTitle(),
                sku.getAttrs(), sku.getImageUrl(), sku.getPriceMinor(), sku.getOriginalPriceMinor(),
                sku.getStatus().name(), spu.getStatus().name());
    }

    private void applySkus(UUID spuId, List<SkuInput> inputs) {
        List<Sku> existing = skus.findBySpuId(spuId);
        Map<UUID, Sku> byId = existing.stream().collect(Collectors.toMap(Sku::getId, Function.identity()));
        Set<UUID> inputIds = inputs.stream()
                .map(SkuInput::id)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<String> finalCodes = new HashSet<>();
        for (Sku sku : existing) {
            if (!inputIds.contains(sku.getId())
                    && !finalCodes.add(sku.getSkuCode().toLowerCase(Locale.ROOT))) {
                throw new BizException(CatalogErrorCode.SKU_CODE_DUPLICATED,
                        "duplicate skuCode: " + sku.getSkuCode());
            }
        }
        for (SkuInput input : inputs) {
            if (!finalCodes.add(input.skuCode().trim().toLowerCase(Locale.ROOT))) {
                throw new BizException(CatalogErrorCode.SKU_CODE_DUPLICATED,
                        "duplicate skuCode: " + input.skuCode());
            }
        }

        Set<UUID> kept = new HashSet<>();
        for (SkuInput input : inputs) {
            if (input.id() == null) {
                Sku sku = createSku(spuId, input);
                skus.save(sku);
                inventoryApi.initialize(sku.getId(), input.initialStock() == null ? 0 : input.initialStock());
                kept.add(sku.getId());
                continue;
            }
            Sku sku = byId.get(input.id());
            if (sku == null) {
                throw new BizException(CatalogErrorCode.SKU_NOT_FOUND, "sku does not belong to this product");
            }
            sku.update(requireText(input.skuCode(), "skuCode", 64), requireText(input.title(), "sku title", 120),
                    input.attrs(), trimToNull(input.imageUrl()), input.priceMinor(), input.originalPriceMinor());
            kept.add(sku.getId());
        }
        existing.stream()
                .filter(sku -> !kept.contains(sku.getId()))
                .forEach(Sku::disable);
    }

    private List<SkuInput> requireSkuInputs(List<SkuInput> inputs) {
        if (inputs == null || inputs.isEmpty()) {
            throw new BizException(CatalogErrorCode.SPU_SKU_REQUIRED, "at least one sku is required");
        }
        Set<String> codes = new HashSet<>();
        for (SkuInput input : inputs) {
            if (input == null) {
                throw new BizException(CommonErrorCode.VALIDATION_FAILED, "sku must not be null");
            }
            String code = requireText(input.skuCode(), "skuCode", 64).toLowerCase(Locale.ROOT);
            if (!codes.add(code)) {
                throw new BizException(CatalogErrorCode.SKU_CODE_DUPLICATED, "duplicate skuCode: " + input.skuCode());
            }
        }
        return inputs;
    }

    private Sku createSku(UUID spuId, SkuInput input) {
        return Sku.create(spuId,
                requireText(input.skuCode(), "skuCode", 64),
                requireText(input.title(), "sku title", 120),
                input.attrs(),
                trimToNull(input.imageUrl()),
                input.priceMinor(),
                input.originalPriceMinor());
    }

    private PageResult<ProductSummary> toPage(Page<Spu> page, int pageNo, int size) {
        List<Spu> content = page.getContent();
        List<UUID> ids = content.stream().map(Spu::getId).toList();
        Map<UUID, List<Sku>> skusBySpu = ids.isEmpty()
                ? Map.of()
                : skus.findBySpuIdIn(ids).stream().collect(Collectors.groupingBy(Sku::getSpuId));
        List<ProductSummary> items = content.stream()
                .map(spu -> toSummary(spu, skusBySpu.getOrDefault(spu.getId(), List.of())))
                .toList();
        return new PageResult<>(items, pageNo, size, page.getTotalElements());
    }

    private static ProductSummary toSummary(Spu spu, List<Sku> skus) {
        long minPrice = skus.stream()
                .filter(Sku::isActive)
                .mapToLong(Sku::getPriceMinor)
                .min()
                .orElse(0L);
        return new ProductSummary(spu.getId(), spu.getMerchantId(), spu.getCategoryId(), spu.getTitle(),
                spu.getSubtitle(), spu.getCoverUrl(), minPrice, spu.getStatus().name(), spu.getCreatedAt());
    }

    private ProductView toView(Spu spu, List<Sku> skuList) {
        return new ProductView(spu.getId(), spu.getMerchantId(), spu.getCategoryId(), spu.getTitle(),
                spu.getSubtitle(), spu.getDescription(), spu.getCoverUrl(), spu.getStatus().name(),
                spu.getAttrs(), spu.getRejectReason(), toSkuViews(skuList), spu.getCreatedAt(), spu.getUpdatedAt());
    }

    private List<SkuView> toSkuViews(List<Sku> skuList) {
        Map<UUID, InventoryApi.StockView> stocks = inventoryApi.getMany(skuList.stream().map(Sku::getId).toList());
        return skuList.stream()
                .map(sku -> new SkuView(sku.getId(), sku.getSkuCode(), sku.getTitle(), sku.getAttrs(),
                        sku.getImageUrl(), sku.getPriceMinor(), sku.getOriginalPriceMinor(),
                        sku.getStatus().name(),
                        Optional.ofNullable(stocks.get(sku.getId())).map(InventoryApi.StockView::available).orElse(0)))
                .toList();
    }

    private List<CategoryNode> buildTree(List<Category> all, boolean activeOnly) {
        Map<UUID, List<Category>> byParent = all.stream()
                .filter(category -> category.getParentId() != null)
                .collect(Collectors.groupingBy(Category::getParentId));
        return all.stream()
                .filter(category -> category.getParentId() == null)
                .map(category -> toNode(category, byParent, activeOnly))
                .filter(Objects::nonNull)
                .toList();
    }

    private static CategoryNode toNode(Category category, Map<UUID, List<Category>> byParent, boolean activeOnly) {
        if (activeOnly && !category.isActive()) {
            return null;
        }
        List<CategoryNode> children = byParent.getOrDefault(category.getId(), List.of()).stream()
                .map(child -> toNode(child, byParent, activeOnly))
                .filter(Objects::nonNull)
                .toList();
        return toNode(category, children);
    }

    private static CategoryNode toNode(Category category, List<CategoryNode> children) {
        return new CategoryNode(category.getId(), category.getParentId(), category.getName(),
                category.getIconUrl(), category.getSort(), category.getLevel(),
                category.getStatus().name(), children);
    }

    private Category requireCategory(UUID categoryId) {
        if (categoryId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "categoryId is required");
        }
        return categories.findById(categoryId)
                .orElseThrow(() -> new BizException(CatalogErrorCode.CATEGORY_NOT_FOUND, "category not found"));
    }

    private Category requireActiveCategory(UUID categoryId) {
        Category category = requireCategory(categoryId);
        if (!category.isActive()) {
            throw new BizException(CatalogErrorCode.CATEGORY_INACTIVE, "category is disabled");
        }
        return category;
    }

    /**
     * 商品只能挂在启用状态的叶子类目上；父类目仅用于导航与聚合。
     */
    private Category requireLeafActiveCategory(UUID categoryId) {
        Category category = requireActiveCategory(categoryId);
        if (categories.existsByParentId(category.getId())) {
            throw new BizException(CatalogErrorCode.CATEGORY_NOT_LEAF,
                    "products can only be assigned to leaf categories");
        }
        return category;
    }

    private static String normalizeKeyword(String keyword) {
        String query = trimToNull(keyword);
        return query == null ? null : escapeLike(query.toLowerCase(Locale.ROOT));
    }

    private static String categoryPath(Category category, boolean includeDescendants) {
        return category == null || !includeDescendants ? null : category.getPath();
    }

    private Spu requireSpu(UUID spuId) {
        if (spuId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "spuId is required");
        }
        return spus.findById(spuId)
                .orElseThrow(() -> new BizException(CatalogErrorCode.SPU_NOT_FOUND, "product not found"));
    }

    private Spu requireOwnedSpu(UUID spuId, UUID merchantId) {
        if (merchantId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "merchantId is required");
        }
        Spu spu = requireSpu(spuId);
        if (!merchantId.equals(spu.getMerchantId())) {
            throw new BizException(CatalogErrorCode.SPU_SCOPE_DENIED, "product does not belong to this merchant");
        }
        return spu;
    }

    private static SpuStatus parseSpuStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return SpuStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "unsupported product status");
        }
    }

    private static CategoryStatus parseCategoryStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return CategoryStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "unsupported category status");
        }
    }

    private static String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, field + " is required");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, field + " is too long");
        }
        return trimmed;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static void validatePaging(int page, int size) {
        if (page < 1 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "page must be >= 1 and size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }
}
