package com.yimo.wiki.api.dto;

import java.util.List;

/**
 * 依赖树节点：前端可以折叠展开的「科技树」。
 *
 * @param qty         本节点还需要多少个（已被自己的库存抵扣过）
 * @param ownedUsed   这一次直接用掉的已有数量
 * @param raw         是否已被认定为最底层材料（不再展开）
 * @param truncated   有配方但受深度限制没有继续展开
 * @param cycle       触发了环路保护
 * @param craftRuns   需要合成几次
 * @param producedQty 合成出的总数量（可能多于需求）
 * @param surplus     多出来的产出
 */
public record TreeNodeDto(
        String itemId,
        String name,
        String englishName,
        String icon,
        String category,
        String source,
        int tier,
        int qty,
        int ownedUsed,
        boolean raw,
        boolean truncated,
        boolean cycle,
        String recipeId,
        String recipeName,
        String stationId,
        String stationName,
        int craftRuns,
        int producedQty,
        int surplus,
        List<TreeNodeDto> children
) {
}
