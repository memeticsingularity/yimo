package com.yimo.wiki.domain;

import java.util.List;

/**
 * 功能设施 / 组件的单个等级。
 *
 * <p>设施等级是「产物 → 房车等级」追溯链的中间层：
 * 做焦糖坚果片需要抓夹烹饪炉 5 级，而烹饪炉 5 级又要求房车 20 级。</p>
 */
public record StationLevel(
        Integer level,
        Integer requiredHomeLevel,
        String unlockText,
        String environment,
        List<String> outputs,
        List<Unlock> unlocks,
        String note
) {

    /**
     * 该级解锁的东西（新配方、新效果、新可购买项……）。
     *
     * @param type   recipe / effect / purchase / feature
     * @param station 解锁配方时指向的设施 id
     * @param text   展示文本
     */
    public record Unlock(String type, String station, String text) {
    }
}
