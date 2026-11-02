package com.yimo.wiki.api.dto;

import java.util.List;

/**
 * 材料清单的一行（已跨子树汇总）。
 */
public record MaterialLineDto(
        String itemId,
        String name,
        String icon,
        String category,
        String source,
        int qty,
        String description,
        List<String> tags
) {
}
