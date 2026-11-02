package com.yimo.wiki.domain;

import java.util.List;

/**
 * 房车（家园）等级。每级有升级条件与解锁内容，
 * 解锁内容会指向功能设施、组件或单纯的功能开放。
 */
public record HomeLevel(
        Integer level,
        String name,
        List<Requirement> requirements,
        List<Unlock> unlocks
) {

    /**
     * 升级条件（宜居值、摆放数量、前置等级……）。
     */
    public record Requirement(String type, String name, Integer value, Integer count, String text) {
    }

    /**
     * 该级解锁的内容。
     *
     * @param type   feature / shop / station / component / recipe
     * @param target 指向的设施或组件 id（type 为 station/component/recipe 时）
     * @param text   展示文本
     */
    public record Unlock(String type, String target, String text) {
    }

    public String displayName() {
        return name == null || name.isBlank() ? "房车 Lv." + level : name;
    }
}
