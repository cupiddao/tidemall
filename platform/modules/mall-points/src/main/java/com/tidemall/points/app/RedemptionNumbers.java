package com.tidemall.points.app;

import java.util.UUID;

/** 兑换订单号的统一生成规则（仅展示用，底层主键仍是 UUID）。 */
public final class RedemptionNumbers {

    private RedemptionNumbers() {
    }

    public static String of(UUID id) {
        return "RD" + id.toString().replace("-", "").substring(0, 12).toUpperCase();
    }
}
