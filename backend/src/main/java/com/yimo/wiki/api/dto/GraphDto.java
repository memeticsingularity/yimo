package com.yimo.wiki.api.dto;

import java.util.List;

/**
 * 关系图切片：只包含与查询目标连通的节点与边，这就是「过滤掉不相关内容」的落点。
 */
public record GraphDto(List<GraphNodeDto> nodes, List<GraphEdgeDto> edges, boolean truncated) {

    /**
     * 图节点。
     *
     * @param level 距离查询目标的最短层数
     */
    public record GraphNodeDto(
            String id,
            String name,
            String icon,
            String category,
            String source,
            int tier,
            boolean craftable,
            int level
    ) {
    }

    /**
     * 有向边：from（消费方）通过某条配方使用 to（被消费方）。
     */
    public record GraphEdgeDto(
            String from,
            String to,
            String kind,
            String recipeId,
            String recipeName,
            int qty
    ) {
    }
}
