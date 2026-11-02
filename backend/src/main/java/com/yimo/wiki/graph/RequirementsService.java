package com.yimo.wiki.graph;

import com.yimo.wiki.api.dto.ItemRequirementsDto;
import com.yimo.wiki.api.dto.RecipeViewDto;
import com.yimo.wiki.api.dto.TreeNodeDto;
import com.yimo.wiki.data.GameDataService;
import com.yimo.wiki.domain.GameData;
import com.yimo.wiki.domain.Item;
import com.yimo.wiki.domain.Recipe;
import com.yimo.wiki.domain.Station;
import com.yimo.wiki.domain.StationLevel;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * 反向追溯：给任意产物，还原出「从房车等级到材料」的完整前置条件。
 *
 * <p>链路顺序：产物 → 默认配方 → 设施等级 → 房车等级；
 * 若配方由组件解锁，再叠一层组件等级 → 房车等级。
 * 同时汇总链路上所有设施各自的等级需求，给出整体最高房车等级要求。</p>
 */
@Service
public class RequirementsService {

    private final GameDataService dataService;
    private final CraftPlanner planner;
    private final com.yimo.wiki.api.ItemQueryService queryService;

    public RequirementsService(GameDataService dataService, CraftPlanner planner,
                               com.yimo.wiki.api.ItemQueryService queryService) {
        this.dataService = dataService;
        this.planner = planner;
        this.queryService = queryService;
    }

    public ItemRequirementsDto trace(String itemId) {
        GameData data = dataService.current();
        Item item = data.findItem(itemId)
                .orElseThrow(() -> new com.yimo.wiki.api.ItemNotFoundException("没有这个物品：" + itemId));

        Optional<Recipe> maybeRecipe = data.defaultRecipe(itemId, null);
        Recipe recipe = maybeRecipe.orElse(null);

        // 依赖树（用于沿链收集所有设施等级需求）
        TreeNodeDto tree = planner.dependencyTree(data, itemId, 1, null);

        Set<String> warnings = new LinkedHashSet<>();
        List<ItemRequirementsDto.LevelNeedDto> levelNeeds = new ArrayList<>();
        int maxHomeLevel = 0;

        if (recipe != null && recipe.station() != null) {
            Station station = data.station(recipe.station()).orElse(null);
            int stationLevel = recipe.stationLevel() == null ? 0 : recipe.stationLevel();
            OptionalInt requiredHome = data.requiredHomeLevelFor(recipe.station(), stationLevel);
            int homeLevel = requiredHome.orElse(0);
            maxHomeLevel = Math.max(maxHomeLevel, homeLevel);
            levelNeeds.add(new ItemRequirementsDto.LevelNeedDto(
                    recipe.station(),
                    station == null ? recipe.station() : station.name(),
                    stationLevel,
                    requiredHome.isPresent() ? homeLevel : null,
                    (station == null ? recipe.station() : station.name())
                            + (stationLevel > 0 ? " " + stationLevel + " 级" : "")
                            + (requiredHome.isPresent() ? "（需房车 " + homeLevel + " 级）" : "")
            ));
            if (station == null) {
                warnings.add("配方引用了未登记的设施：" + recipe.station());
            }
        }

        // 组件解锁层：找到「解锁了这条配方」的那个组件等级
        ItemRequirementsDto.ComponentRefDto component = null;
        if (recipe != null && recipe.unlockByComponent() != null) {
            Station comp = data.station(recipe.unlockByComponent()).orElse(null);
            if (comp != null) {
                StationLevel matchingLevel = comp.levels().stream()
                        .filter(l -> l.unlocks() != null && l.unlocks().stream()
                                .anyMatch(u -> "recipe".equals(u.type())))
                        .findFirst()
                        .orElse(comp.levels().isEmpty() ? null : comp.levels().get(comp.levels().size() - 1));
                int compLevel = matchingLevel == null ? comp.maxLevel() : matchingLevel.level();
                int homeLevel = matchingLevel != null && matchingLevel.requiredHomeLevel() != null
                        ? matchingLevel.requiredHomeLevel() : 0;
                maxHomeLevel = Math.max(maxHomeLevel, homeLevel);
                levelNeeds.add(new ItemRequirementsDto.LevelNeedDto(
                        comp.id(), comp.name(), compLevel,
                        homeLevel > 0 ? homeLevel : null,
                        "组件 " + comp.name() + " " + compLevel + " 级解锁配方"
                                + (homeLevel > 0 ? "（需房车 " + homeLevel + " 级）" : "")
                ));
                String unlockText = matchingLevel == null ? "" :
                        (matchingLevel.unlockText() == null ? "" : matchingLevel.unlockText());
                component = new ItemRequirementsDto.ComponentRefDto(
                        comp.id(), comp.name(), compLevel, homeLevel > 0 ? homeLevel : null, unlockText);
            } else {
                warnings.add("配方引用了未登记的组件：" + recipe.unlockByComponent());
            }
        }

        // 沿依赖树收集下游所有设施等级需求（材料本身可能也要设施产出）
        collectDownstreamNeeds(data, tree, levelNeeds, warnings);
        for (ItemRequirementsDto.LevelNeedDto need : levelNeeds) {
            if (need.requiredHomeLevel() != null) {
                maxHomeLevel = Math.max(maxHomeLevel, need.requiredHomeLevel());
            }
        }

        ItemRequirementsDto.StationRefDto stationRef = null;
        if (recipe != null && recipe.station() != null) {
            Station station = data.station(recipe.station()).orElse(null);
            int stationLevel = recipe.stationLevel() == null ? 0 : recipe.stationLevel();
            OptionalInt requiredHome = data.requiredHomeLevelFor(recipe.station(), stationLevel);
            stationRef = new ItemRequirementsDto.StationRefDto(
                    recipe.station(),
                    station == null ? recipe.station() : station.name(),
                    station == null ? "🛠" : station.icon(),
                    stationLevel,
                    requiredHome.isPresent() ? requiredHome.getAsInt() : null,
                    station == null ? null : station.category()
            );
        }

        RecipeViewDto recipeView = recipe == null ? null
                : queryService.toRecipeView(data, recipe);

        return new ItemRequirementsDto(
                item.id(),
                item.name(),
                item.icon(),
                recipeView,
                stationRef,
                stationRef == null ? null : stationRef.requiredHomeLevel(),
                component,
                item.environment(),
                item.workload(),
                item.energy(),
                List.copyOf(levelNeeds),
                maxHomeLevel,
                List.copyOf(warnings)
        );
    }

    private void collectDownstreamNeeds(GameData data, TreeNodeDto node,
                                        List<ItemRequirementsDto.LevelNeedDto> out, Set<String> warnings) {
        for (TreeNodeDto child : node.children()) {
            Optional<Recipe> childRecipe = data.defaultRecipe(child.itemId(), null);
            if (childRecipe.isPresent() && childRecipe.get().station() != null) {
                Recipe recipe = childRecipe.get();
                Station station = data.station(recipe.station()).orElse(null);
                int stationLevel = recipe.stationLevel() == null ? 0 : recipe.stationLevel();
                OptionalInt requiredHome = data.requiredHomeLevelFor(recipe.station(), stationLevel);
                // 去重：同一设施同一级只记一次
                boolean already = out.stream().anyMatch(n ->
                        n.stationId().equals(recipe.station())
                                && n.stationLevel() != null && n.stationLevel() == stationLevel);
                if (!already) {
                    out.add(new ItemRequirementsDto.LevelNeedDto(
                            recipe.station(),
                            station == null ? recipe.station() : station.name(),
                            stationLevel,
                            requiredHome.isPresent() ? requiredHome.getAsInt() : null,
                            (station == null ? recipe.station() : station.name())
                                    + (stationLevel > 0 ? " " + stationLevel + " 级" : "")
                                    + "（材料：" + child.name() + "）"
                    ));
                }
            }
            collectDownstreamNeeds(data, child, out, warnings);
        }
    }
}
