package com.yimo.wiki.api.dto;

import java.util.List;

/**
 * 一条合成步骤（已按「先做底层」排序）。
 */
public record CraftStepDto(
        int step,
        String recipeId,
        String recipeName,
        String outputItemId,
        String outputName,
        String outputIcon,
        String stationId,
        String stationName,
        int runs,
        int outputQtyPerRun,
        int totalOutput,
        Integer secondsPerRun,
        Long totalSeconds,
        List<IngredientLineDto> ingredients
) {

    /**
     * 步骤中的材料行。
     */
    public record IngredientLineDto(
            String itemId,
            String name,
            String icon,
            int qtyPerRun,
            int qtyTotal
    ) {
    }
}
