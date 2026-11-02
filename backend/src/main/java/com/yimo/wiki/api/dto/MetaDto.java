package com.yimo.wiki.api.dto;

import java.time.Instant;
import java.util.List;

/**
 * 数据元信息：前端首屏用它渲染分类、数据版本与健康告警。
 */
public record MetaDto(
        String version,
        String updatedAt,
        Instant loadedAt,
        int itemCount,
        int recipeCount,
        int stationCount,
        List<String> categories,
        List<String> sourceKinds,
        List<StationViewDto> stations,
        List<String> dataSources,
        List<String> warnings
) {

    /**
     * 工作站视图。
     */
    public record StationViewDto(String id, String name, String icon, String description, String unlock,
                                 boolean craftable) {
    }
}
