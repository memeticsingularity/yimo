package com.yimo.wiki.api.dto;

import com.yimo.wiki.domain.StationLevel;

import java.util.List;

/**
 * 设施详情：等级列表 + 每级解锁的配方。
 */
public record StationDetailDto(
        String id,
        String name,
        String icon,
        String category,
        String subcategory,
        String description,
        int maxLevel,
        List<LevelDto> levels
) {

    /**
     * 单个等级的完整视图。
     */
    public record LevelDto(
            Integer level,
            Integer requiredHomeLevel,
            String unlockText,
            String environment,
            List<String> outputs,
            List<StationLevel.Unlock> unlocks,
            List<RecipeViewDto> recipes,
            String note
    ) {
    }
}
