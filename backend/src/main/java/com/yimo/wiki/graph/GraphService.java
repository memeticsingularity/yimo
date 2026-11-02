package com.yimo.wiki.graph;

import com.yimo.wiki.api.dto.GraphDto;
import com.yimo.wiki.domain.GameData;
import com.yimo.wiki.domain.Item;
import com.yimo.wiki.domain.Recipe;
import com.yimo.wiki.domain.RecipeIngredient;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 关系图切片。
 *
 * <p>「输入一个产物就过滤掉不相关的内容」在这里实现：从目标节点出发做定向 BFS，
 * 只把可达节点和它们的边返回给前端，其余数据一律不出现在响应里。</p>
 */
@Component
public class GraphService {

    private static final int DEFAULT_LIMIT = 600;

    /**
     * 遍历方向。
     */
    public enum Direction {
        /** 顺着配方往下：做它需要什么 */
        DOWN,
        /** 逆着配方往上：它能用来做什么 */
        UP,
        /** 双向，得到一个局部连通子图 */
        BOTH;

        public static Direction parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return BOTH;
            }
            String value = raw.trim().toUpperCase(Locale.ROOT);
            for (Direction direction : values()) {
                if (direction.name().equals(value)) {
                    return direction;
                }
            }
            throw new IllegalArgumentException("direction 只支持 down / up / both，收到：" + raw);
        }
    }

    /**
     * 一条待遍历的有向边。
     */
    private record Edge(String from, String to, String recipeId, String recipeName, int qty) {
    }

    public GraphDto slice(GameData data, String rootId, Integer depth, Direction direction, Integer limit) {
        int maxNodes = limit == null || limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, 5000);
        if (rootId == null || rootId.isBlank()) {
            return wholeGraph(data, maxNodes);
        }
        if (data.findItem(rootId).isEmpty()) {
            throw new IllegalArgumentException("未知物品：" + rootId);
        }
        int maxDepth = depth == null || depth <= 0 ? 3 : Math.min(depth, 32);

        Map<String, Integer> levels = new LinkedHashMap<>();
        Deque<String> queue = new ArrayDeque<>();
        levels.put(rootId, 0);
        queue.add(rootId);
        boolean truncated = false;

        while (!queue.isEmpty()) {
            String current = queue.poll();
            int level = levels.get(current);
            if (level >= maxDepth) {
                continue;
            }
            for (Edge edge : edgesOf(data, current, direction)) {
                // 边固定存成「消费方 -> 被消费方」；往下走取 to，往上走取 from，
                // 双向时取「另一个端点」，三种情况用同一个表达式表达
                String next = edge.from().equals(current) ? edge.to() : edge.from();
                if (levels.containsKey(next)) {
                    continue;
                }
                if (levels.size() >= maxNodes) {
                    truncated = true;
                    continue;
                }
                levels.put(next, level + 1);
                queue.add(next);
            }
        }

        Set<String> keep = new LinkedHashSet<>(levels.keySet());
        List<GraphDto.GraphEdgeDto> edges = new ArrayList<>();
        for (String id : keep) {
            for (Edge edge : edgesOf(data, id, direction)) {
                if (keep.contains(edge.to())) {
                    edges.add(new GraphDto.GraphEdgeDto(edge.from(), edge.to(), "ingredient",
                            edge.recipeId(), edge.recipeName(), edge.qty()));
                }
            }
        }

        List<GraphDto.GraphNodeDto> nodes = keep.stream()
                .map(id -> toNode(data, id, levels.getOrDefault(id, 0)))
                .toList();
        return new GraphDto(nodes, edges, truncated);
    }

    /** 全量图：不指定目标时给前端一个「总览」入口。 */
    private GraphDto wholeGraph(GameData data, int maxNodes) {
        Map<String, Integer> levels = new LinkedHashMap<>();
        List<GraphDto.GraphEdgeDto> edges = new ArrayList<>();
        List<Item> items = data.items();
        boolean truncated = items.size() > maxNodes;
        List<Item> kept = truncated ? items.subList(0, maxNodes) : items;
        Set<String> ids = new LinkedHashSet<>();
        for (Item item : kept) {
            ids.add(item.id());
            levels.put(item.id(), item.tier());
        }
        for (String id : ids) {
            for (Edge edge : edgesOf(data, id, Direction.DOWN)) {
                if (ids.contains(edge.to())) {
                    edges.add(new GraphDto.GraphEdgeDto(edge.from(), edge.to(), "ingredient",
                            edge.recipeId(), edge.recipeName(), edge.qty()));
                }
            }
        }
        List<GraphDto.GraphNodeDto> nodes = kept.stream()
                .map(item -> toNode(data, item.id(), item.tier()))
                .toList();
        return new GraphDto(nodes, edges, truncated);
    }

    private List<Edge> edgesOf(GameData data, String itemId, Direction direction) {
        List<Edge> result = new ArrayList<>();
        if (direction == Direction.DOWN || direction == Direction.BOTH) {
            for (Recipe recipe : data.producersOf(itemId)) {
                for (RecipeIngredient ingredient : recipe.ingredients()) {
                    result.add(new Edge(itemId, ingredient.itemId(), recipe.id(), recipe.name(), ingredient.qty()));
                }
            }
        }
        if (direction == Direction.UP || direction == Direction.BOTH) {
            for (Recipe recipe : data.consumersOf(itemId)) {
                result.add(new Edge(recipe.outputItemId(), itemId, recipe.id(), recipe.name(), 1));
            }
        }
        return result;
    }

    private GraphDto.GraphNodeDto toNode(GameData data, String itemId, int level) {
        Item item = data.itemOrPlaceholder(itemId);
        return new GraphDto.GraphNodeDto(item.id(), item.name(), item.icon(), item.category(),
                item.source(), item.tier(), data.isCraftable(itemId), level);
    }
}
