package com.yimo.wiki.domain;

/**
 * 配方产出，独立成对象是为了以后支持「一次产出多个不同物品」的配方。
 */
public record OutputSpec(String itemId, Integer qty) {

    public OutputSpec normalized() {
        return new OutputSpec(itemId, qty == null || qty <= 0 ? 1 : qty);
    }
}
