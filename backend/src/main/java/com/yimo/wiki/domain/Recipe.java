package com.yimo.wiki.domain;

import java.util.List;

/**
 * 一条合成配方。
 *
 * <p>同一个 output 可以有多条配方（基础配方 / 高速配方 / 活动配方），
 * {@code priority} 越大越优先，前端也可以显式指定 recipeId 覆盖默认选择。</p>
 *
 * @param id                 配方 id
 * @param name               配方名
 * @param output             产出
 * @param ingredients        输入材料
 * @param station            设施 id（对应 Station），可为空表示徒手
 * @param stationLevel       需要的设施等级（如林地 3 级）
 * @param unlockByComponent  解锁该配方的组件 id（如生态模块 Lv.8 解锁林地高速配方）
 * @param seconds            单次耗时（秒）
 * @param priority           默认配方选择优先级，默认 0
 * @param unlock             解锁条件描述
 * @param notes              备注
 * @param tags               标签
 */
public record Recipe(
        String id,
        String name,
        OutputSpec output,
        List<RecipeIngredient> ingredients,
        String station,
        Integer stationLevel,
        String unlockByComponent,
        Integer seconds,
        Integer priority,
        String unlock,
        String notes,
        List<String> tags
) {

    public Recipe normalized() {
        return new Recipe(
                id,
                name == null || name.isBlank() ? id : name,
                output == null ? null : output.normalized(),
                ingredients == null
                        ? List.of()
                        : ingredients.stream().filter(i -> i != null && i.itemId() != null)
                        .map(RecipeIngredient::normalized).toList(),
                station == null || station.isBlank() ? null : station,
                stationLevel,
                unlockByComponent == null || unlockByComponent.isBlank() ? null : unlockByComponent,
                seconds,
                priority == null ? 0 : priority,
                unlock,
                notes,
                tags == null ? List.of() : List.copyOf(tags)
        );
    }

    public String outputItemId() {
        return output == null ? null : output.itemId();
    }

    public int outputQty() {
        return output == null || output.qty() == null ? 1 : output.qty();
    }
}
