package com.yimo.wiki.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.util.Map;

/**
 * 合成计划请求。
 *
 * @param targetId         目标产物 id
 * @param quantity         目标数量，默认 1
 * @param owned            手上已有的东西（itemId -> 数量），从顶层开始逐级抵扣
 * @param maxDepth         展开深度上限，默认 16，防止脏数据导致无限展开
 * @param recipeOverrides  指定某些物品用哪条配方（itemId -> recipeId）
 * @param includeStations  是否额外算出工作站本身的建造需求，默认 true
 */
public record CraftPlanRequest(
        @NotBlank(message = "targetId 不能为空")
        String targetId,

        @Min(value = 1, message = "quantity 至少为 1")
        @Max(value = 9999, message = "quantity 最多 9999")
        Integer quantity,

        Map<String, Integer> owned,
        Integer maxDepth,
        Map<String, String> recipeOverrides,
        Boolean includeStations
) {
}
