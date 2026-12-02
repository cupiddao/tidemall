package com.tidemall.catalog.api;

import java.util.UUID;

public interface StorageApi {

    StoredFile upload(UUID merchantId, String filename, String contentType, byte[] data);

    record StoredFile(String key, String url) {
    }
}
