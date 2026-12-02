package com.tidemall.__PKG__.api;

import java.util.UUID;

/**
 * 跨模块唯一入口。其它模块只能依赖本接口及其 DTO，不得直接访问 domain/infra。
 */
public interface __TYPE__Api {

    __TYPE__View get(UUID id);

    record __TYPE__View(UUID id, String name, long priceMinor, String currency) {
    }
}
