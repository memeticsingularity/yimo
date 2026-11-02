package com.yimo.wiki.api.dto;

import java.util.List;

/**
 * 「做这个产物需要满足什么条件」的追溯结果。
 *
 * <p>这是反向链路：产物 → 配方 → 设施等级 → 房车等级，
 * 再带上环境、工作量、能量等数值。</p>
 */
public record ItemRequirementsDto(
        String itemId,
        String name,
        String icon,
        RecipeViewDto recipe,
        StationRefDto station,
        Integer requiredHomeLevel,
        ComponentRefDto unlockedByComponent,
        String environment,
        Integer workloadSeconds,
        Integer energy,
        List<LevelNeedDto> levelNeeds,
        Integer maxRequiredHomeLevel,
        List<String> warnings
) {

    /**
     * 用到的设施及等级。
     */
    public record StationRefDto(String id, String name, String icon, Integer level,
                                Integer requiredHomeLevel, String category) {
    }

    /**
     * 解锁该配方的组件（如果有）。
     */
    public record ComponentRefDto(String id, String name, Integer level, Integer requiredHomeLevel,
                                  String unlockText) {
    }

    /**
     * 链路上每一个「设施 → 所需房车等级」的节点。
     */
    public record LevelNeedDto(
            String stationId,
            String stationName,
            Integer stationLevel,
            Integer requiredHomeLevel,
            String reason
    ) {
    }
}
