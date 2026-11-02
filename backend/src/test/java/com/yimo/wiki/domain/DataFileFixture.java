package com.yimo.wiki.domain;

import java.util.List;

/**
 * 测试夹具：用最少的物品复现关键拓扑（多层链、多配方、环）。
 */
public final class DataFileFixture {

    private DataFileFixture() {
    }

    private static Item item(String id, String name, String source, int tier) {
        return new Item(id, name, null, "material", tier, "📦", source, List.of(), null, null, null, null);
    }

    private static Recipe recipe(String id, String outputItemId, int outputQty, String station, int priority,
                                 RecipeIngredient... ingredients) {
        return new Recipe(id, id, new OutputSpec(outputItemId, outputQty), List.of(ingredients),
                station, null, null, 10, priority, null, null, List.of());
    }

    private static RecipeIngredient ing(String itemId, int qty) {
        return new RecipeIngredient(itemId, qty);
    }

    private static Station bench() {
        StationLevel level1 = new StationLevel(1, 1, "初始解锁", null, null, null, null);
        return new Station("bench", "建造台", "🔨", "功能设施", "建造", "测试建造台", List.of(level1));
    }

    /**
     * log(基础) -> plank(徒手) -> desk(需要建造台)，另有双配方物品 incense。
     */
    public static GameData desktopSet() {
        List<Item> items = List.of(
                item("log", "原木", "gather", 1),
                item("plank", "木板", "craft", 2),
                item("bench", "建造台", "craft", 2),
                item("desk", "桌子", "craft", 3),
                item("incense", "香晶", "craft", 2),
                item("honey", "蜂蜜", "drop", 1),
                item("resin", "树脂", "gather", 1),
                item("sand", "晶砂", "gather", 1)
        );
        List<Recipe> recipes = List.of(
                recipe("recipe:plank", "plank", 1, null, 0, ing("log", 2)),
                recipe("recipe:bench", "bench", 1, null, 0, ing("plank", 1)),
                // 桌子要用建造台，因此建造台会作为工作站出现在计划里
                recipe("recipe:desk", "desk", 1, "bench", 0, ing("plank", 2), ing("bench", 1)),
                recipe("recipe:incense-slow", "incense", 1, null, 10, ing("honey", 2), ing("resin", 1)),
                recipe("recipe:incense-fast", "incense", 1, null, 20, ing("sand", 1))
        );
        return GameData.assemble("test", "2026-11-02", List.of("fixture"), items, recipes,
                List.of(bench()), List.of());
    }

    /**
     * powder 每次产 2 个，用 3 个晶砂。
     */
    public static GameData powderSet() {
        List<Item> items = List.of(
                item("sand", "晶砂", "gather", 1),
                item("powder", "晶砂粉", "craft", 2)
        );
        List<Recipe> recipes = List.of(recipe("recipe:powder", "powder", 2, null, 0, ing("sand", 3)));
        return GameData.assemble("test", "2026-11-02", List.of("fixture"), items, recipes,
                List.of(), List.of());
    }

    /**
     * a <-> b 互为材料，用于验证环保护。
     */
    public static GameData cyclicSet() {
        List<Item> items = List.of(
                item("a", "甲", "craft", 1),
                item("b", "乙", "craft", 1)
        );
        List<Recipe> recipes = List.of(
                recipe("recipe:a", "a", 1, null, 0, ing("b", 1)),
                recipe("recipe:b", "b", 1, null, 0, ing("a", 1))
        );
        return GameData.assemble("test", "2026-11-02", List.of("fixture"), items, recipes,
                List.of(), List.of());
    }
}
