package com.tidemall.catalog.api;

import java.util.UUID;

public interface StorageApi {

    StoredFile upload(UUID merchantId, String filename, String contentType, byte[] data);

    /** 通用上传：按业务目录（如 points）归档，供非商户场景（后台积分商品封面）复用。 */
    StoredFile upload(String folder, String filename, String contentType, byte[] data);

    record StoredFile(String key, String url) {
    }
}
