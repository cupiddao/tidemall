package com.tidemall.app.admin.web;

import com.tidemall.catalog.api.StorageApi;
import com.tidemall.common.core.BizException;
import com.tidemall.common.core.PageResult;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.common.security.RequireRole;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.points.api.PointsAdminApi;
import com.tidemall.points.api.PointsApi;
import com.tidemall.points.api.PointsYieldApi;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/v1/points")
@RequireRole("PLATFORM_ADMIN")
public class PointsController {

    private static final DateTimeFormatter EXPORT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final long MAX_COVER_BYTES = 2 * 1024 * 1024;

    private final PointsAdminApi pointsAdminApi;
    private final StorageApi storageApi;
    private final PointsYieldApi pointsYieldApi;

    public PointsController(PointsAdminApi pointsAdminApi, StorageApi storageApi,
                            PointsYieldApi pointsYieldApi) {
        this.pointsAdminApi = pointsAdminApi;
        this.storageApi = storageApi;
        this.pointsYieldApi = pointsYieldApi;
    }

    @GetMapping("/yield-settings")
    public ApiResponse<PointsYieldApi.YieldSettingsView> yieldSettings() {
        return ApiResponse.ok(pointsYieldApi.settings());
    }

    @PutMapping("/yield-settings")
    public ApiResponse<PointsYieldApi.YieldSettingsView> updateYieldSettings(
            @Valid @RequestBody PointsYieldApi.UpdateYieldSettingsCommand command) {
        return ApiResponse.ok(pointsYieldApi.updateSettings(command));
    }

    private static final java.util.Set<String> ALLOWED_COVER_TYPES =
            java.util.Set.of("image/png", "image/jpeg", "image/webp", "image/gif");

    /** 校验文件头，避免仅靠客户端 Content-Type 伪造上传 HTML/SVG。 */
    private static boolean looksLikeImage(byte[] data) {
        if (data == null || data.length < 12) {
            return false;
        }
        if ((data[0] & 0xFF) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G') {
            return true;
        }
        if ((data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF) {
            return true;
        }
        if (data[0] == 'G' && data[1] == 'I' && data[2] == 'F' && data[3] == '8') {
            return true;
        }
        return data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P';
    }

    /** 上传积分商品封面：复用 catalog 的 MinIO 存储，返回公网 URL 供 coverUrl 使用。 */
    @PostMapping(value = "/media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<StorageApi.StoredFile> uploadCover(@RequestPart("file") MultipartFile file)
            throws IOException {
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_COVER_TYPES.contains(contentType.toLowerCase())) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "仅支持 PNG/JPEG/WebP/GIF 图片");
        }
        if (file.getSize() > MAX_COVER_BYTES) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "封面图片不能超过 2MB");
        }
        byte[] bytes = file.getBytes();
        if (!looksLikeImage(bytes)) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "图片文件内容不合法");
        }
        return ApiResponse.ok(storageApi.upload("points", file.getOriginalFilename(),
                contentType, bytes));
    }

    @GetMapping("/products")
    public ApiResponse<List<PointsApi.ProductView>> products() {
        return ApiResponse.ok(pointsAdminApi.listProducts());
    }

    @PostMapping("/products")
    public ApiResponse<PointsApi.ProductView> createProduct(
            @Valid @RequestBody PointsAdminApi.CreateProductCommand command) {
        return ApiResponse.ok(pointsAdminApi.createProduct(command));
    }

    @PostMapping("/products/{productId}:status")
    public ApiResponse<PointsApi.ProductView> changeStatus(
            @PathVariable UUID productId,
            @Valid @RequestBody PointsAdminApi.ChangeStatusCommand command) {
        return ApiResponse.ok(pointsAdminApi.changeProductStatus(productId, command));
    }

    @PutMapping("/products/{productId}")
    public ApiResponse<PointsApi.ProductView> updateProduct(
            @PathVariable UUID productId,
            @Valid @RequestBody PointsAdminApi.UpdateProductCommand command) {
        return ApiResponse.ok(pointsAdminApi.updateProduct(productId, command));
    }

    @DeleteMapping("/products/{productId}")
    public ApiResponse<Void> deleteProduct(@PathVariable UUID productId) {
        pointsAdminApi.deleteProduct(productId);
        return ApiResponse.ok(null);
    }

    @GetMapping("/users/{wallet}")
    public ApiResponse<PointsAdminApi.PointsAdminView> account(@PathVariable String wallet) {
        return ApiResponse.ok(pointsAdminApi.account(wallet));
    }

    @PostMapping("/grants")
    public ApiResponse<PointsAdminApi.PointsAdminView> grant(
            @Valid @RequestBody PointsAdminApi.GrantCommand command) {
        return ApiResponse.ok(pointsAdminApi.grant(command));
    }

    @GetMapping("/ledger")
    public ApiResponse<List<PointsAdminApi.LedgerView>> ledger(
            @RequestParam(required = false) UUID userId) {
        if (userId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "userId is required");
        }
        return ApiResponse.ok(pointsAdminApi.ledger(userId));
    }

    @GetMapping("/grants")
    public ApiResponse<PageResult<PointsAdminApi.AdminGrantView>> grants(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdTo,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(pointsAdminApi.searchGrants(keyword, createdFrom, createdTo, page, size));
    }

    @GetMapping("/grants/export")
    public ResponseEntity<byte[]> exportGrants(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdTo) {
        List<PointsAdminApi.AdminGrantView> items = new ArrayList<>();
        int page = 1;
        while (true) {
            PageResult<PointsAdminApi.AdminGrantView> result =
                    pointsAdminApi.searchGrants(keyword, createdFrom, createdTo, page, 200);
            items.addAll(result.items());
            if (result.items().isEmpty() || items.size() >= result.total()) {
                break;
            }
            page++;
        }
        List<List<?>> rows = new ArrayList<>();
        for (PointsAdminApi.AdminGrantView item : items) {
            List<Object> row = new ArrayList<>();
            row.add(item.id());
            row.add(item.userId());
            row.add(item.wallet() == null ? "" : item.wallet());
            row.add(item.loginName() == null ? "" : item.loginName());
            row.add(item.nickname() == null ? "" : item.nickname());
            row.add(item.points());
            row.add(item.balanceAfter());
            row.add(item.remark() == null ? "" : item.remark());
            row.add(item.createdAt() == null ? ""
                    : EXPORT_TIME.format(item.createdAt().atZone(ZoneId.of("Asia/Shanghai"))));
            rows.add(row);
        }
        return CsvExport.csv("积分发放记录.csv",
                List.of("发放单号", "用户ID", "钱包地址", "登录账号", "昵称",
                        "发放积分", "发放后余额", "备注", "发放时间"),
                rows);
    }

    @GetMapping("/team-summary")
    public ApiResponse<PointsAdminApi.TeamSummaryView> teamSummary(
            @RequestParam String identifier) {
        return ApiResponse.ok(pointsAdminApi.teamSummary(identifier));
    }

    @GetMapping("/redemptions")
    public ApiResponse<PageResult<PointsAdminApi.AdminRedemptionView>> redemptions(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String teamOf,
            @RequestParam(required = false) UUID productId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdTo,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(pointsAdminApi.searchRedemptions(keyword, teamOf, productId, status,
                createdFrom, createdTo, page, size));
    }

    @GetMapping("/redemptions/export")
    public ResponseEntity<byte[]> exportRedemptions(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String teamOf,
            @RequestParam(required = false) UUID productId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdTo) {
        List<PointsAdminApi.AdminRedemptionView> items = new ArrayList<>();
        int page = 1;
        while (true) {
            PageResult<PointsAdminApi.AdminRedemptionView> result = pointsAdminApi.searchRedemptions(
                    keyword, teamOf, productId, status, createdFrom, createdTo, page, 200);
            items.addAll(result.items());
            if (result.items().isEmpty() || items.size() >= result.total()) {
                break;
            }
            page++;
        }
        List<List<?>> rows = new ArrayList<>();
        for (PointsAdminApi.AdminRedemptionView item : items) {
            List<Object> row = new ArrayList<>();
            row.add(item.id());
            row.add(item.userId());
            row.add(item.wallet() == null ? "" : item.wallet());
            row.add(item.loginName() == null ? "" : item.loginName());
            row.add(item.nickname() == null ? "" : item.nickname());
            row.add(item.productTitle());
            row.add(item.pointsCost());
            row.add(item.quantity());
            row.add("COMPLETED".equals(item.status()) ? "兑换成功" : "已取消");
            row.add(item.createdAt() == null ? ""
                    : EXPORT_TIME.format(item.createdAt().atZone(ZoneId.of("Asia/Shanghai"))));
            rows.add(row);
        }
        return CsvExport.csv("积分兑换记录.csv",
                List.of("兑换单号", "用户ID", "钱包地址", "登录账号", "昵称",
                        "商品名称", "消耗积分", "兑换份数", "状态", "兑换时间"),
                rows);
    }
}
