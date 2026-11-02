package com.yimo.wiki.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 一份不可变的数据快照 + 从配方推导出的索引。
 *
 * <p>图论视角：item 是节点，recipe 的每个 ingredient 是一条 item -> ingredient 的有向边，
 * 方向定义为「消费方 -> 被消费方」，所以顺着边走下去就是「做它需要什么」，
 * 逆着边（consumers）走下去就是「它能用来做什么」。这正是前端要求的那层 neo4j 效果。</p>
 *
 * <p>整体不可变，因此热重载时直接换整份快照即可，无需考虑并发修改。</p>
 */
public final class GameData {

    private final String version;
    private final String updatedAt;
    private final List<String> dataSources;
    private final Instant loadedAt;
    private final Map<String, Item> items;
    private final List<Recipe> recipes;
    private final Map<String, Station> stations;
    private final Map<String, List<Recipe>> producers;
    private final Map<String, List<Recipe>> consumers;
    private final List<HomeLevel> homeLevels;
    private final List<String> warnings;

    private GameData(String version,
                     String updatedAt,
                     List<String> dataSources,
                     Map<String, Item> items,
                     List<Recipe> recipes,
                     Map<String, Station> stations,
                     Map<String, List<Recipe>> producers,
                     Map<String, List<Recipe>> consumers,
                     List<HomeLevel> homeLevels,
                     List<String> warnings) {
        this.version = version;
        this.updatedAt = updatedAt;
        this.dataSources = List.copyOf(dataSources);
        this.loadedAt = Instant.now();
        // 用不可变 LinkedHashMap 而不是 Map.copyOf：顺序（层级 -> 名称）要保留给前端浏览
        this.items = Collections.unmodifiableMap(new LinkedHashMap<>(items));
        this.recipes = List.copyOf(recipes);
        this.stations = Collections.unmodifiableMap(new LinkedHashMap<>(stations));
        this.producers = Collections.unmodifiableMap(new LinkedHashMap<>(producers));
        this.consumers = Collections.unmodifiableMap(new LinkedHashMap<>(consumers));
        this.homeLevels = homeLevels == null ? List.of() : List.copyOf(homeLevels);
        this.warnings = List.copyOf(warnings);
    }

    /**
     * 由合并后的原始数据装配快照：规范化、建索引、做引用与环路校验。
     */
    public static GameData assemble(String version,
                                    String updatedAt,
                                    List<String> dataSources,
                                    List<Item> rawItems,
                                    List<Recipe> rawRecipes,
                                    List<Station> rawStations,
                                    List<HomeLevel> rawLevels) {
        List<String> warnings = new ArrayList<>();
        Map<String, Item> items = new LinkedHashMap<>();
        for (Item raw : rawItems) {
            if (raw == null || raw.id() == null || raw.id().isBlank()) {
                warnings.add("跳过一条缺少 id 的 item 记录");
                continue;
            }
            Item item = raw.normalized();
            if (items.putIfAbsent(item.id(), item) != null) {
                warnings.add("item id 重复，已保留先出现的定义：" + item.id());
            }
        }

        Map<String, Station> stations = new LinkedHashMap<>();
        for (Station raw : rawStations) {
            if (raw == null || raw.id() == null || raw.id().isBlank()) {
                warnings.add("跳过一条缺少 id 的 station 记录");
                continue;
            }
            Station station = raw.normalized();
            if (stations.putIfAbsent(station.id(), station) != null) {
                warnings.add("station id 重复，已保留先出现的定义：" + station.id());
            }
        }

        List<Recipe> recipes = new ArrayList<>();
        Set<String> recipeIds = new LinkedHashSet<>();
        for (Recipe raw : rawRecipes) {
            if (raw == null || raw.id() == null || raw.id().isBlank()) {
                warnings.add("跳过一条缺少 id 的 recipe 记录");
                continue;
            }
            Recipe recipe = raw.normalized();
            if (recipe.outputItemId() == null) {
                warnings.add("配方缺少 output.itemId，已跳过：" + recipe.id());
                continue;
            }
            if (!recipeIds.add(recipe.id())) {
                warnings.add("recipe id 重复，已跳过：" + recipe.id());
                continue;
            }
            if (!items.containsKey(recipe.outputItemId())) {
                warnings.add("配方 " + recipe.id() + " 的产出 " + recipe.outputItemId() + " 不在 items 中（仍会参与计算）");
            }
            for (RecipeIngredient ingredient : recipe.ingredients()) {
                if (!items.containsKey(ingredient.itemId())) {
                    warnings.add("配方 " + recipe.id() + " 引用了未知材料 " + ingredient.itemId()
                            + "，该材料会被当作基础材料处理");
                }
            }
            if (recipe.station() != null && !stations.containsKey(recipe.station())) {
                warnings.add("配方 " + recipe.id() + " 引用了未知工作站 " + recipe.station());
            }
            recipes.add(recipe);
        }

        // 产出索引：同一产出按 优先度降序 + 配方 id 升序，保证默认配方选择稳定可复现
        Map<String, List<Recipe>> producers = new LinkedHashMap<>();
        Map<String, List<Recipe>> consumers = new LinkedHashMap<>();
        for (Recipe recipe : recipes) {
            producers.computeIfAbsent(recipe.outputItemId(), k -> new ArrayList<>()).add(recipe);
            for (RecipeIngredient ingredient : recipe.ingredients()) {
                consumers.computeIfAbsent(ingredient.itemId(), k -> new ArrayList<>()).add(recipe);
            }
        }
        Comparator<Recipe> preference = Comparator
                .comparingInt((Recipe r) -> r.priority() == null ? 0 : r.priority()).reversed()
                .thenComparing(Recipe::id);
        producers.replaceAll((k, v) -> List.copyOf(v.stream().sorted(preference).toList()));

        List<Recipe> sortedRecipes = recipes.stream()
                .sorted(Comparator.comparing(Recipe::id))
                .toList();

        // 排序后的 item 列表（按层级、名称）便于前端浏览
        Map<String, Item> sortedItems = new LinkedHashMap<>();
        items.values().stream()
                .sorted(Comparator.comparingInt(Item::tier).thenComparing(Item::name))
                .forEach(i -> sortedItems.put(i.id(), i));

        GameData data = new GameData(
                version == null ? "unknown" : version,
                updatedAt,
                dataSources,
                sortedItems,
                sortedRecipes,
                stations,
                producers,
                consumers,
                rawLevels == null ? List.of() : rawLevels,
                List.of()
        );
        warnings.addAll(data.detectCycles());
        return new GameData(
                data.version, data.updatedAt, dataSources, sortedItems, sortedRecipes,
                stations, producers, consumers,
                rawLevels == null ? List.of() : rawLevels,
                List.copyOf(warnings)
        );
    }

    /** 环检测：配方向依赖图里有环会让展开无限递归，加载时就告诉用户。 */
    private List<String> detectCycles() {
        List<String> found = new ArrayList<>();
        Set<String> visited = new LinkedHashSet<>();
        Set<String> stack = new LinkedHashSet<>();
        for (String id : items.keySet()) {
            dfsCycle(id, visited, stack, found);
        }
        return found;
    }

    private void dfsCycle(String itemId, Set<String> visited, Set<String> stack, List<String> found) {
        if (stack.contains(itemId)) {
            found.add("检测到配方环路：" + String.join(" -> ", stack) + " -> " + itemId);
            return;
        }
        if (!visited.add(itemId)) {
            return;
        }
        List<Recipe> candidates = producers.get(itemId);
        if (candidates == null || candidates.isEmpty()) {
            return;
        }
        stack.add(itemId);
        for (Recipe recipe : candidates) {
            for (RecipeIngredient ingredient : recipe.ingredients()) {
                dfsCycle(ingredient.itemId(), visited, stack, found);
            }
        }
        stack.remove(itemId);
    }

    public String version() {
        return version;
    }

    public String updatedAt() {
        return updatedAt;
    }

    public List<String> dataSources() {
        return dataSources;
    }

    public Instant loadedAt() {
        return loadedAt;
    }

    public List<String> warnings() {
        return warnings;
    }

    public List<Item> items() {
        return List.copyOf(items.values());
    }

    public Map<String, Item> itemMap() {
        return items;
    }

    public List<Recipe> recipes() {
        return recipes;
    }

    public Map<String, Station> stationMap() {
        return stations;
    }

    public List<Station> stations() {
        return List.copyOf(stations.values());
    }

    public Optional<Item> findItem(String id) {
        return Optional.ofNullable(id == null ? null : items.get(id));
    }

    /** 未知 id 也返回一个占位 item，保证接口不会因为脏数据 500。 */
    public Item itemOrPlaceholder(String id) {
        Item item = id == null ? null : items.get(id);
        return item != null ? item : new Item(id, id, null, "unknown", 99, "❔", "unknown", List.of(), null, null, null, null);
    }

    public List<Recipe> producersOf(String itemId) {
        return producers.getOrDefault(itemId, List.of());
    }

    public List<Recipe> consumersOf(String itemId) {
        return consumers.getOrDefault(itemId, List.of());
    }

    public boolean isCraftable(String itemId) {
        return !producersOf(itemId).isEmpty();
    }

    public Optional<Station> station(String id) {
        return Optional.ofNullable(id == null ? null : stations.get(id));
    }

    /**
     * 默认配方选择：显式覆盖优先，其次优先度最高的那条。
     */
    public Optional<Recipe> defaultRecipe(String itemId, Map<String, String> overrides) {
        List<Recipe> candidates = producersOf(itemId);
        if (candidates.isEmpty()) {
            return Optional.empty();
        }
        if (overrides != null) {
            String pinned = overrides.get(itemId);
            if (pinned != null) {
                Optional<Recipe> match = candidates.stream().filter(r -> r.id().equals(pinned)).findFirst();
                if (match.isPresent()) {
                    return match;
                }
            }
        }
        return Optional.of(candidates.get(0));
    }

    public Set<String> categories() {
        Set<String> result = new LinkedHashSet<>();
        items.values().forEach(i -> result.add(i.category()));
        return result;
    }

    public List<HomeLevel> homeLevels() {
        return homeLevels;
    }

    public java.util.Optional<HomeLevel> homeLevel(int level) {
        return homeLevels.stream().filter(l -> l.level() != null && l.level() == level).findFirst();
    }

    /**
     * 追溯链辅助：某设施某级需要的房车等级。
     */
    public java.util.OptionalInt requiredHomeLevelFor(String stationId, int stationLevel) {
        Station station = stationId == null ? null : stations.get(stationId);
        if (station == null) {
            return java.util.OptionalInt.empty();
        }
        return station.level(stationLevel)
                .map(l -> l.requiredHomeLevel() == null
                        ? java.util.OptionalInt.empty()
                        : java.util.OptionalInt.of(l.requiredHomeLevel()))
                .orElse(java.util.OptionalInt.empty());
    }

    /**
     * 组件解锁查询：某组件解锁了哪些配方。
     */
    public List<Recipe> recipesUnlockedBy(String componentId) {
        return recipes.stream()
                .filter(r -> componentId.equals(r.unlockByComponent()))
                .toList();
    }

    /**
     * 设施产出查询：该设施（某级）能产出哪些配方。
     */
    public List<Recipe> recipesOfStation(String stationId) {
        return recipes.stream()
                .filter(r -> stationId.equals(r.station()))
                .toList();
    }

    public Set<String> sourceKinds() {
        Set<String> result = new LinkedHashSet<>();
        items.values().forEach(i -> result.add(i.source()));
        return result;
    }
}
