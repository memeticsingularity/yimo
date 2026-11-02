package com.yimo.wiki.api.dto;

import java.util.List;

/**
 * 物品详情：既有「怎么造出来」，也有「能用来做什么」，这两侧就是图上的双向邻接。
 */
public record ItemDetailDto(
        String id,
        String name,
        String englishName,
        String icon,
        String category,
        String source,
        int tier,
        String description,
        List<String> tags,
        boolean craftable,
        List<RecipeViewDto> producedBy,
        List<RecipeViewDto> usedBy
) {
}
