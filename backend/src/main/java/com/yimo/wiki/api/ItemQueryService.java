package com.yimo.wiki.api;

import com.yimo.wiki.api.dto.ItemDetailDto;
import com.yimo.wiki.api.dto.ItemListDto;
import com.yimo.wiki.api.dto.ItemSummaryDto;
import com.yimo.wiki.api.dto.RecipeViewDto;
import com.yimo.wiki.data.GameDataService;
import com.yimo.wiki.domain.GameData;
import com.yimo.wiki.domain.Item;
import com.yimo.wiki.domain.Recipe;
import com.yimo.wiki.domain.RecipeIngredient;
import com.yimo.wiki.domain.Station;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 物品检索与视图组装；把领域对象翻译成前端友好的 DTO。
 */
@Service
public class ItemQueryService {

    private static final int MAX_LIMIT = 500;

    private final GameDataService dataService;

    public ItemQueryService(GameDataService dataService) {
        this.dataService = dataService;
    }

    public ItemListDto list(String keyword, String category, String source, Integer limit) {
        GameData data = dataService.current();
        int max = limit == null || limit <= 0 ? MAX_LIMIT : Math.min(limit, MAX_LIMIT);
        String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);

        List<Item> matched = data.items().stream()
                .filter(item -> category == null || category.isBlank() || category.equals(item.category()))
                .filter(item -> source == null || source.isBlank() || source.equals(item.source()))
                .filter(item -> kw.isEmpty() || matches(item, kw))
                .sorted(matchRanking(data, kw))
                .toList();

        List<ItemSummaryDto> items = matched.stream().limit(max).map(item -> toSummary(data, item)).toList();
        return new ItemListDto(matched.size(), items);
    }

    public ItemDetailDto detail(String itemId) {
        GameData data = dataService.current();
        Item item = data.findItem(itemId).orElseThrow(() -> new ItemNotFoundException("没有这个物品：" + itemId));
        List<RecipeViewDto> producedBy = data.producersOf(itemId).stream().map(r -> toRecipeView(data, r)).toList();
        List<RecipeViewDto> usedBy = data.consumersOf(itemId).stream().map(r -> toRecipeView(data, r)).toList();
        return new ItemDetailDto(
                item.id(), item.name(), item.englishName(), item.icon(), item.category(), item.source(),
                item.tier(), item.description(), item.tags(), !producedBy.isEmpty(), producedBy, usedBy
        );
    }

    public ItemSummaryDto toSummary(GameData data, Item item) {
        return new ItemSummaryDto(item.id(), item.name(), item.englishName(), item.icon(), item.category(),
                item.source(), item.tier(), data.isCraftable(item.id()), item.tags());
    }

    public RecipeViewDto toRecipeView(GameData data, Recipe recipe) {
        Item output = data.itemOrPlaceholder(recipe.outputItemId());
        Station station = data.station(recipe.station()).orElse(null);
        List<RecipeViewDto.IngredientViewDto> ingredients = new ArrayList<>(recipe.ingredients().size());
        for (RecipeIngredient ingredient : recipe.ingredients()) {
            Item material = data.itemOrPlaceholder(ingredient.itemId());
            ingredients.add(new RecipeViewDto.IngredientViewDto(material.id(), material.name(), material.icon(),
                    ingredient.qty()));
        }
        return new RecipeViewDto(
                recipe.id(),
                recipe.name(),
                output.id(),
                output.name(),
                output.icon(),
                recipe.outputQty(),
                station == null ? null : station.id(),
                station == null ? null : station.name(),
                recipe.seconds(),
                recipe.unlock(),
                recipe.notes(),
                recipe.tags(),
                ingredients
        );
    }

    private boolean matches(Item item, String keyword) {
        return contains(item.id(), keyword)
                || contains(item.name(), keyword)
                || contains(item.englishName(), keyword)
                || item.tags().stream().anyMatch(tag -> contains(tag, keyword));
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(keyword);
    }

    /** 完全匹配 -> 前缀匹配 -> 其它，同级再按层级、名称排序。 */
    private Comparator<Item> matchRanking(GameData data, String keyword) {
        return Comparator
                .comparingInt((Item item) -> rank(item, keyword))
                .thenComparingInt(Item::tier)
                .thenComparing(Item::name);
    }

    private int rank(Item item, String keyword) {
        if (keyword.isEmpty()) {
            return 1;
        }
        String id = item.id() == null ? "" : item.id().toLowerCase(Locale.ROOT);
        String name = item.name() == null ? "" : item.name().toLowerCase(Locale.ROOT);
        if (id.equals(keyword) || name.equals(keyword)) {
            return 0;
        }
        if (name.startsWith(keyword) || id.startsWith(keyword)) {
            return 1;
        }
        return 2;
    }
}
