package com.yimo.wiki.api.dto;

import java.util.List;

/**
 * 「做某个产物需要什么」的完整答案。
 */
public record PlanResultDto(
        String targetId,
        String targetName,
        String targetIcon,
        int quantity,
        int maxDepth,
        TreeNodeDto tree,
        List<MaterialLineDto> rawMaterials,
        List<CraftStepDto> steps,
        List<StationUsageDto> stations,
        List<TreeNodeDto> stationRequirements,
        int totalCraftRuns,
        Long totalSeconds,
        List<String> warnings
) {

    /**
     * 本次计划会用到的 workstation。
     */
    public record StationUsageDto(
            String id,
            String name,
            String icon,
            String unlock,
            int recipeCount
    ) {
    }
}
