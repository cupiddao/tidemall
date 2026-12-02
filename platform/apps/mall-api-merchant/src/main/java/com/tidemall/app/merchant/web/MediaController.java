package com.tidemall.app.merchant.web;

import com.tidemall.catalog.api.StorageApi;
import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.web.ApiResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

@RestController
@RequestMapping("/api/merchant/v1/media")
public class MediaController {

    private final StorageApi storageApi;
    private final MerchantScope merchantScope;

    public MediaController(StorageApi storageApi, MerchantScope merchantScope) {
        this.storageApi = storageApi;
        this.merchantScope = merchantScope;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<StorageApi.StoredFile> upload(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @RequestPart("file") MultipartFile file) throws IOException {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        CurrentUser.requireId();
        if (file.getContentType() == null || !file.getContentType().startsWith("image/")) {
            throw new IllegalArgumentException("only image uploads are supported");
        }
        return ApiResponse.ok(storageApi.upload(merchantId, file.getOriginalFilename(),
                file.getContentType(), file.getBytes()));
    }
}
