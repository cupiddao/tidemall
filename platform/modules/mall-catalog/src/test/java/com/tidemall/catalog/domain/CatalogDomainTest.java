package com.tidemall.catalog.domain;

import com.tidemall.catalog.api.CatalogErrorCode;
import com.tidemall.common.core.BizException;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CatalogDomainTest {

    @Test
    void categoryPathIsBuiltFromParent() {
        Category root = Category.create(null, null, "Digital", null, 0, 1);
        Category child = Category.create(root.getId(), root.getPath(), "Phones", null, 1, 2);

        assertThat(root.getPath()).isEqualTo(root.getId().toString());
        assertThat(child.getPath()).isEqualTo(root.getId() + "/" + child.getId());
        assertThat(child.getLevel()).isEqualTo(2);
    }

    @Test
    void thirdLevelCategoryPathSupportsSubtreePrefixLookup() {
        Category root = Category.create(null, null, "Digital", null, 0, 1);
        Category child = Category.create(root.getId(), root.getPath(), "Phones", null, 0, 2);
        Category leaf = Category.create(child.getId(), child.getPath(), "Smartphones", null, 0, 3);

        assertThat(leaf.getPath()).isEqualTo(root.getId() + "/" + child.getId() + "/" + leaf.getId());
        // 子树检索使用 "<path>/%" 前缀：祖先路径必须能命中，自身路径不能命中自身
        assertThat(leaf.getPath()).startsWith(root.getPath() + "/");
        assertThat(leaf.getPath()).startsWith(child.getPath() + "/");
        assertThat(child.getPath()).doesNotStartWith(child.getPath() + "/");
    }

    @Test
    void categoryLevelIsCappedAtThree() {
        assertThatThrownBy(() -> Category.create(null, null, "L4", null, 0, 4))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CatalogErrorCode.CATEGORY_LEVEL_EXCEEDED);
    }

    @Test
    void productLifecycle() {
        Spu spu = Spu.draft(UUID.randomUUID(), UUID.randomUUID(), "iPhone", "128G", null, null, Map.of());

        assertThat(spu.getStatus()).isEqualTo(SpuStatus.DRAFT);
        spu.submitForReview();
        assertThat(spu.getStatus()).isEqualTo(SpuStatus.PENDING);
        spu.approve();
        assertThat(spu.getStatus()).isEqualTo(SpuStatus.ON_SALE);
        spu.takeOffSale();
        assertThat(spu.getStatus()).isEqualTo(SpuStatus.OFF_SALE);
        spu.submitForReview();
        assertThat(spu.getStatus()).isEqualTo(SpuStatus.PENDING);
    }

    @Test
    void illegalProductTransitionIsRejected() {
        Spu spu = Spu.draft(UUID.randomUUID(), UUID.randomUUID(), "iPhone", null, null, null, Map.of());

        assertThatThrownBy(spu::approve)
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CatalogErrorCode.SPU_ILLEGAL_STATE);
    }

    @Test
    void skuPriceRules() {
        UUID spuId = UUID.randomUUID();
        assertThatThrownBy(() -> Sku.create(spuId, "A", "Standard", Map.of(), null, 0, null))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CatalogErrorCode.SKU_PRICE_INVALID);

        assertThatThrownBy(() -> Sku.create(spuId, "A", "Standard", Map.of(), null, 100, 90L))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CatalogErrorCode.SKU_PRICE_INVALID);
    }
}
