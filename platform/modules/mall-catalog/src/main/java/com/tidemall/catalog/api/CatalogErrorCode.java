package com.tidemall.catalog.api;

import com.tidemall.common.core.ErrorCode;

public enum CatalogErrorCode implements ErrorCode {

    CATEGORY_NOT_FOUND(404),
    CATEGORY_INACTIVE(409),
    /** 商品只能挂在叶子类目上，父类目不可直接关联商品。 */
    CATEGORY_NOT_LEAF(400),
    CATEGORY_LEVEL_EXCEEDED(400),
    CATEGORY_NAME_DUPLICATED(409),
    CATEGORY_HAS_CHILDREN(409),
    CATEGORY_IN_USE(409),
    SPU_NOT_FOUND(404),
    SPU_SCOPE_DENIED(403),
    SPU_ILLEGAL_STATE(409),
    SPU_NOT_EDITABLE(409),
    SPU_SKU_REQUIRED(400),
    SKU_NOT_FOUND(404),
    SKU_CODE_DUPLICATED(400),
    SKU_PRICE_INVALID(400),
    REVIEW_REASON_REQUIRED(400);

    private final int httpStatus;

    CatalogErrorCode(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public int httpStatus() {
        return httpStatus;
    }
}
