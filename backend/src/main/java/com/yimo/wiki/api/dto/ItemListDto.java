package com.yimo.wiki.api.dto;

import java.util.List;

/**
 * 搜索结果包一层，前端好做「共 N 条」。
 */
public record ItemListDto(int total, List<ItemSummaryDto> items) {
}
