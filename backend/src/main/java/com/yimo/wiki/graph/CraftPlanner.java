package com.yimo.wiki.graph;

import com.yimo.wiki.api.dto.CraftPlanRequest;
import com.yimo.wiki.api.dto.CraftStepDto;
import com.yimo.wiki.api.dto.MaterialLineDto;
import com.yimo.wiki.api.dto.PlanResultDto;
import com.yimo.wiki.api.dto.TreeNodeDto;
import com.yimo.wiki.domain.GameData;
import com.yimo.wiki.domain.Item;
import com.yimo.wiki.domain.Recipe;
import com.yimo.wiki.domain.RecipeIngredient;
import com.yimo.wiki.domain.Station;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 依赖展开与合成计划。
 *
 * <p>规则（都与游戏里的直觉一致，写在文档里避免歧义）：</p>
 * <ul>
 *   <li>从目标出发，只要该物品有配方就继续展开，直到没有配方为止，那些叶子就是「基础材料」；</li>
 *   <li>合成次数按产出取整：需要 3 个、每次产 2 个 -> 做 2 次，多出来的记在 surplus；</li>
 *   <li>自己已有的库存从上层开始逐级抵扣，抵扣掉的子树不再展开；</li>
 *   <li>遇环、超深度都会截断并写进 warnings，不做静默死循环；</li>
 *   <li>合成步骤按「先底层后上层」的拓扑序输出。</li>
 * </ul>
 */
@Component
public class CraftPlanner {

    private static final int DEFAULT_MAX_DEPTH = 16;
    private static final int HARD_MAX_DEPTH = 64;

    public PlanResultDto plan(GameData data, CraftPlanRequest request) {
        int quantity = request.quantity() == null ? 1 : Math.max(1, Math.min(request.quantity(), 9999));
        int maxDepth = request.maxDepth() == null
                ? DEFAULT_MAX_DEPTH
                : Math.max(1, Math.min(request.maxDepth(), HARD_MAX_DEPTH));
        Map<String, Integer> owned = request.owned() == null ? Map.of() : request.owned();
        Map<String, String> overrides = request.recipeOverrides() == null ? Map.of() : request.recipeOverrides();
        boolean includeStations = request.includeStations() == null || request.includeStations();

        Ctx ctx = new Ctx(data, owned, overrides, maxDepth);
        TreeNodeDto tree = resolve(ctx, request.targetId(), quantity, 0, new ArrayDeque<>());

        List<MaterialLineDto> rawMaterials = ctx.rawNeeds.entrySet().stream()
                .map(entry -> {
                    Item item = data.itemOrPlaceholder(entry.getKey());
                    return new MaterialLineDto(item.id(), item.name(), item.icon(), item.category(),
                            item.source(), entry.getValue(), item.description(), item.tags());
                })
                .sorted(Comparator.comparingInt(MaterialLineDto::qty).reversed()
                        .thenComparing(MaterialLineDto::name))
                .toList();

        List<Recipe> orderedRecipes = orderRecipes(ctx);
        List<CraftStepDto> steps = toSteps(ctx, orderedRecipes);
        long totalSeconds = steps.stream().mapToLong(s -> s.totalSeconds() == null ? 0 : s.totalSeconds()).sum();
        int totalRuns = steps.stream().mapToInt(CraftStepDto::runs).sum();

        List<PlanResultDto.StationUsageDto> stations = stationsOf(data, orderedRecipes);
        List<TreeNodeDto> stationRequirements = includeStations
                ? stationRequirements(data, stations, owned, overrides, Math.min(maxDepth, 8))
                : List.of();

        Item target = data.itemOrPlaceholder(request.targetId());
        return new PlanResultDto(
                target.id(),
                target.name(),
                target.icon(),
                quantity,
                maxDepth,
                tree,
                rawMaterials,
                steps,
                stations,
                stationRequirements,
                totalRuns,
                totalSeconds,
                List.copyOf(ctx.warnings)
        );
    }

    /** 只要依赖树，不要材料清单 / 步骤（GET /items/{id}/tree 用）。 */
    public TreeNodeDto dependencyTree(GameData data, String targetId, int quantity, String recipeId) {
        Map<String, String> overrides = recipeId == null ? Map.of() : Map.of(targetId, recipeId);
        Ctx ctx = new Ctx(data, Map.of(), overrides, DEFAULT_MAX_DEPTH);
        return resolve(ctx, targetId, Math.max(1, quantity), 0, new ArrayDeque<>());
    }

    private TreeNodeDto resolve(Ctx ctx, String itemId, int needQty, int depth, Deque<String> path) {
        Item item = ctx.data.itemOrPlaceholder(itemId);
        if (ctx.data.findItem(itemId).isEmpty()) {
            ctx.warn("引用了未知物品：" + itemId);
        }

        int ownedAvailable = ctx.ownedLeft.getOrDefault(itemId, 0);
        int fromOwned = Math.min(ownedAvailable, needQty);
        if (fromOwned > 0) {
            ctx.ownedLeft.put(itemId, ownedAvailable - fromOwned);
        }
        int remaining = needQty - fromOwned;

        if (remaining <= 0) {
            return node(ctx, item, 0, fromOwned, true, false, false, null, 0, 0, List.of());
        }
        if (path.contains(itemId)) {
            ctx.warn("检测到配方环路，已停止展开：" + String.join(" -> ", path) + " -> " + itemId);
            ctx.rawNeeds.merge(itemId, remaining, Integer::sum);
            return node(ctx, item, remaining, fromOwned, true, false, true, null, 0, 0, List.of());
        }

        Optional<Recipe> maybeRecipe = ctx.data.defaultRecipe(itemId, ctx.overrides);
        if (maybeRecipe.isEmpty()) {
            if ("craft".equals(item.source())) {
                ctx.warn("物品 " + itemId + " 的 source 是 craft，但没有任何配方，按基础材料处理");
            }
            ctx.rawNeeds.merge(itemId, remaining, Integer::sum);
            return node(ctx, item, remaining, fromOwned, true, false, false, null, 0, 0, List.of());
        }

        Recipe recipe = maybeRecipe.get();
        if (depth >= ctx.maxDepth) {
            ctx.warn("展开深度超过 " + ctx.maxDepth + " 层，已在 " + itemId + " 处截断");
            ctx.rawNeeds.merge(itemId, remaining, Integer::sum);
            return node(ctx, item, remaining, fromOwned, true, true, false, recipe, 0, 0, List.of());
        }

        int outputQty = recipe.outputQty();
        int runs = ceilDiv(remaining, outputQty);
        int totalOutput = runs * outputQty;
        ctx.recipeRuns.merge(recipe.id(), runs, Integer::sum);

        path.addLast(itemId);
        List<TreeNodeDto> children = new ArrayList<>(recipe.ingredients().size());
        for (RecipeIngredient ingredient : recipe.ingredients()) {
            children.add(resolve(ctx, ingredient.itemId(), ingredient.qty() * runs, depth + 1, path));
        }
        path.removeLast();

        return node(ctx, item, remaining, fromOwned, false, false, false, recipe,
                runs, totalOutput, List.copyOf(children));
    }

    /**
     * 拓扑排序：材料的配方必须排在消费它的配方之前。
     */
    private List<Recipe> orderRecipes(Ctx ctx) {
        List<Recipe> ordered = new ArrayList<>();
        Set<String> done = new HashSet<>();
        Set<String> visiting = new HashSet<>();
        for (String recipeId : new ArrayList<>(ctx.recipeRuns.keySet())) {
            visit(ctx, recipeId, done, visiting, ordered);
        }
        return ordered;
    }

    private void visit(Ctx ctx, String recipeId, Set<String> done, Set<String> visiting, List<Recipe> ordered) {
        if (done.contains(recipeId) || visiting.contains(recipeId)) {
            return;
        }
        Recipe recipe = ctx.recipeById(recipeId);
        if (recipe == null) {
            return;
        }
        visiting.add(recipeId);
        for (RecipeIngredient ingredient : recipe.ingredients()) {
            ctx.data.defaultRecipe(ingredient.itemId(), ctx.overrides)
                    .map(Recipe::id)
                    .filter(ctx.recipeRuns::containsKey)
                    .ifPresent(childId -> visit(ctx, childId, done, visiting, ordered));
        }
        visiting.remove(recipeId);
        if (done.add(recipeId)) {
            ordered.add(recipe);
        }
    }

    private List<CraftStepDto> toSteps(Ctx ctx, List<Recipe> orderedRecipes) {
        List<CraftStepDto> steps = new ArrayList<>(orderedRecipes.size());
        int index = 1;
        for (Recipe recipe : orderedRecipes) {
            int runs = ctx.recipeRuns.getOrDefault(recipe.id(), 0);
            if (runs <= 0) {
                continue;
            }
            Item output = ctx.data.itemOrPlaceholder(recipe.outputItemId());
            Station station = ctx.data.station(recipe.station()).orElse(null);
            Long totalSeconds = recipe.seconds() == null ? null : (long) recipe.seconds() * runs;
            List<CraftStepDto.IngredientLineDto> ingredients = recipe.ingredients().stream()
                    .map(ingredient -> {
                        Item item = ctx.data.itemOrPlaceholder(ingredient.itemId());
                        return new CraftStepDto.IngredientLineDto(item.id(), item.name(), item.icon(),
                                ingredient.qty(), ingredient.qty() * runs);
                    })
                    .toList();
            steps.add(new CraftStepDto(
                    index++,
                    recipe.id(),
                    recipe.name(),
                    output.id(),
                    output.name(),
                    output.icon(),
                    station == null ? null : station.id(),
                    station == null ? null : station.name(),
                    runs,
                    recipe.outputQty(),
                    runs * recipe.outputQty(),
                    recipe.seconds(),
                    totalSeconds,
                    ingredients
            ));
        }
        return steps;
    }

    private List<PlanResultDto.StationUsageDto> stationsOf(GameData data, List<Recipe> recipes) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Recipe recipe : recipes) {
            if (recipe.station() != null) {
                counts.merge(recipe.station(), 1, Integer::sum);
            }
        }
        List<PlanResultDto.StationUsageDto> result = new ArrayList<>();
        counts.forEach((stationId, count) -> {
            Station station = data.station(stationId).orElse(null);
            Item asItem = data.findItem(stationId).orElse(null);
            String name = station != null ? station.name() : asItem != null ? asItem.name() : stationId;
            String icon = station != null ? station.icon() : asItem != null ? asItem.icon() : "🛠";
            // 解锁条件取该设施最高一级的 unlockText
            String unlock = station == null ? null : station.levels().stream()
                    .reduce((a, b) -> b)
                    .map(l -> l.unlockText())
                    .orElse(null);
            result.add(new PlanResultDto.StationUsageDto(stationId, name, icon, unlock, count));
        });
        return result;
    }

    /**
     * 工作站本身如果要造出来，单独算一次（只展开一层，不再递归工作站）。
     */
    private List<TreeNodeDto> stationRequirements(GameData data,
                                                  List<PlanResultDto.StationUsageDto> stations,
                                                  Map<String, Integer> owned,
                                                  Map<String, String> overrides,
                                                  int maxDepth) {
        List<TreeNodeDto> result = new ArrayList<>();
        for (PlanResultDto.StationUsageDto station : stations) {
            if (!data.isCraftable(station.id())) {
                continue;
            }
            Ctx ctx = new Ctx(data, owned, overrides, maxDepth);
            result.add(resolve(ctx, station.id(), 1, 0, new ArrayDeque<>()));
        }
        return result;
    }

    private TreeNodeDto node(Ctx ctx,
                             Item item,
                             int qty,
                             int ownedUsed,
                             boolean raw,
                             boolean truncated,
                             boolean cycle,
                             Recipe recipe,
                             int runs,
                             int producedQty,
                             List<TreeNodeDto> children) {
        Station station = recipe == null ? null : ctx.data.station(recipe.station()).orElse(null);
        int surplus = Math.max(0, producedQty - qty);
        return new TreeNodeDto(
                item.id(),
                item.name(),
                item.englishName(),
                item.icon(),
                item.category(),
                item.source(),
                item.tier(),
                qty,
                ownedUsed,
                raw,
                truncated,
                cycle,
                recipe == null ? null : recipe.id(),
                recipe == null ? null : recipe.name(),
                station == null ? null : station.id(),
                station == null ? null : station.name(),
                runs,
                producedQty,
                surplus,
                children
        );
    }

    private static int ceilDiv(int a, int b) {
        return b <= 0 ? a : (a + b - 1) / b;
    }

    /** 一次计划的解析状态；每次请求一个，天然线程安全。 */
    private static final class Ctx {
        private final GameData data;
        private final Map<String, Integer> ownedLeft;
        private final Map<String, String> overrides;
        private final int maxDepth;
        private final Map<String, Integer> rawNeeds = new LinkedHashMap<>();
        private final Map<String, Integer> recipeRuns = new LinkedHashMap<>();
        private final Set<String> warnings = new LinkedHashSet<>();
        private final Map<String, Recipe> recipesById = new HashMap<>();

        private Ctx(GameData data, Map<String, Integer> owned, Map<String, String> overrides, int maxDepth) {
            this.data = data;
            this.ownedLeft = new LinkedHashMap<>(owned == null ? Map.of() : owned);
            this.overrides = overrides == null ? Map.of() : overrides;
            this.maxDepth = maxDepth;
            data.recipes().forEach(r -> recipesById.put(r.id(), r));
        }

        private Recipe recipeById(String id) {
            return recipesById.get(id);
        }

        private void warn(String message) {
            warnings.add(message);
        }
    }
}
