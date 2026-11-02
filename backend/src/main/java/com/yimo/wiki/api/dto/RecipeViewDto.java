package com.yimo.wiki.api.dto;

import java.util.List;

/**
 * 配方视图：域对象 + 已翻译好的名称，前端不用二次查表。
 */
public record RecipeViewDto(
        String id,
        String name,
        String outputItemId,
        String outputName,
        String outputIcon,
        int outputQty,
        String stationId,
        String stationName,
        Integer seconds,
        String unlock,
        String notes,
        List<String> tags,
        List<IngredientViewDto> ingredients
) {

    /**
     * 配方中的一行材料。
     */
    public record IngredientViewDto(String itemId, String name, String icon, int qty) {
    }
}
