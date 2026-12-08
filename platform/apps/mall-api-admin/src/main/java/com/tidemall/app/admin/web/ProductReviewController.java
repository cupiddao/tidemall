package com.tidemall.app.admin.web;

import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.catalog.api.StorageApi;
import com.tidemall.common.core.PageResult;
import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.security.RequireRole;
import com.tidemall.common.web.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.MediaType;

import java.io.IOException;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/v1/products")
@RequireRole("PLATFORM_ADMIN")
public class ProductReviewController {

    private static final long MAX_COVER_BYTES = 2 * 1024 * 1024;

    private final CatalogApi catalogApi;
    private final PlatformProductService platformProductService;
    private final StorageApi storageApi;

    public ProductReviewController(CatalogApi catalogApi, PlatformProductService platformProductService,
                                   StorageApi storageApi) {
        this.catalogApi = catalogApi;
        this.platformProductService = platformProductService;
        this.storageApi = storageApi;
    }

    /** 发布商品封面上传：校验图片后写入对象存储，返回公网 URL。 */
    @PostMapping(value = "/media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<StorageApi.StoredFile> uploadCover(@RequestPart("file") MultipartFile file)
            throws IOException {
        byte[] bytes = ImageUploads.requireImage(file, MAX_COVER_BYTES);
        return ApiResponse.ok(storageApi.upload("products", file.getOriginalFilename(),
                file.getContentType(), bytes));
    }

    @GetMapping("/{spuId}")
    public ApiResponse<CatalogApi.ProductView> detail(@PathVariable UUID spuId) {
        return ApiResponse.ok(platformProductService.get(spuId));
    }

    @PutMapping("/{spuId}")
    public ApiResponse<CatalogApi.ProductView> update(@PathVariable UUID spuId,
            @Valid @RequestBody PlatformProductService.PlatformProductCommand command) {
        return ApiResponse.ok(platformProductService.update(CurrentUser.requireId(), spuId, command));
    }

    @PostMapping
    public ApiResponse<CatalogApi.ProductView> publish(
            @Valid @RequestBody PlatformProductService.PlatformProductCommand command) {
        return ApiResponse.ok(platformProductService.publish(CurrentUser.requireId(), command));
    }

    @GetMapping
    public ApiResponse<PageResult<CatalogApi.ProductSummary>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) UUID merchantId,
            @RequestParam(required = false) UUID categoryId,
            // 默认按类目子树检索；显式传 false 可精确匹配该类目
            @RequestParam(defaultValue = "true") boolean includeDescendants,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        String filter = status == null || status.isBlank() ? "PENDING" : status;
        if ("ALL".equalsIgnoreCase(filter)) {
            filter = null;
        }
        return ApiResponse.ok(catalogApi.searchForReview(keyword, merchantId, categoryId, filter,
                includeDescendants, page, size));
    }

    @PostMapping("/{spuId}:approve")
    public ApiResponse<CatalogApi.ProductView> approve(@PathVariable UUID spuId) {
        return ApiResponse.ok(catalogApi.approveProduct(spuId, CurrentUser.requireId()));
    }

    @PostMapping("/{spuId}:reject")
    public ApiResponse<CatalogApi.ProductView> reject(@PathVariable UUID spuId,
                                                      @Valid @RequestBody ReviewRequest request) {
        return ApiResponse.ok(catalogApi.rejectProduct(spuId, CurrentUser.requireId(), request.reason()));
    }

    public record ReviewRequest(@NotBlank @Size(max = 500) String reason) {
    }
}
