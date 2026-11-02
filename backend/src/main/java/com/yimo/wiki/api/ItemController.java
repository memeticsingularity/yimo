package com.yimo.wiki.api;

import com.yimo.wiki.api.dto.ItemDetailDto;
import com.yimo.wiki.api.dto.ItemListDto;
import com.yimo.wiki.api.dto.TreeNodeDto;
import com.yimo.wiki.data.GameDataService;
import com.yimo.wiki.graph.CraftPlanner;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 物品检索、详情、依赖树。
 */
@RestController
@RequestMapping("/api/v1/items")
public class ItemController {

    private final ItemQueryService queryService;
    private final CraftPlanner planner;
    private final GameDataService dataService;

    public ItemController(ItemQueryService queryService, CraftPlanner planner, GameDataService dataService) {
        this.queryService = queryService;
        this.planner = planner;
        this.dataService = dataService;
    }

    /**
     * 搜索 / 浏览。这是前端输入框的远程数据源。
     */
    @GetMapping
    public ItemListDto list(@RequestParam(required = false) String keyword,
                            @RequestParam(required = false) String category,
                            @RequestParam(required = false) String source,
                            @RequestParam(required = false) Integer limit) {
        return queryService.list(keyword, category, source, limit);
    }

    /**
     * 物品详情：怎么造出来 + 能用来做什么。
     */
    @GetMapping("/{id}")
    public ItemDetailDto detail(@PathVariable String id) {
        return queryService.detail(id);
    }

    /**
     * 依赖树（只返回树结构，材料清单与步骤请用 POST /craft/plan）。
     */
    @GetMapping("/{id}/tree")
    public TreeNodeDto tree(@PathVariable String id,
                            @RequestParam(defaultValue = "1") int qty,
                            @RequestParam(required = false) String recipeId) {
        return planner.dependencyTree(dataService.current(), id, qty, recipeId);
    }
}
