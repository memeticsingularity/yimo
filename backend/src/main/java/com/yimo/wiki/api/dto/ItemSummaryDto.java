package com.yimo.wiki.api.dto;

import java.util.List;

/**
 * 列表 / 搜索里的物品摘要。
 */
public record ItemSummaryDto(
        String id,
        String name,
        String englishName,
        String icon,
        String category,
        String source,
        int tier,
        boolean craftable,
        List<String> tags
) {
}
