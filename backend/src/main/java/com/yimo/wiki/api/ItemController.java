package com.yimo.wiki.api;

import com.yimo.wiki.api.dto.ItemDetailDto;
import com.yimo.wiki.api.dto.ItemListDto;
import com.yimo.wiki.api.dto.ItemRequirementsDto;
import com.yimo.wiki.api.dto.TreeNodeDto;
import com.yimo.wiki.data.GameDataService;
import com.yimo.wiki.graph.CraftPlanner;
import com.yimo.wiki.graph.RequirementsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 物品模块：检索、详情、依赖树与反向前置条件。
 */
@RestController
@RequestMapping("/api/items")
public class ItemController {

    private final ItemQueryService queryService;
    private final CraftPlanner planner;
    private final RequirementsService requirementsService;
    private final GameDataService dataService;

    public ItemController(ItemQueryService queryService, CraftPlanner planner,
                          RequirementsService requirementsService, GameDataService dataService) {
        this.queryService = queryService;
        this.planner = planner;
        this.requirementsService = requirementsService;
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
     * 依赖树（只返回树结构，材料清单与步骤请用 POST /api/craft/plan）。
     */
    @GetMapping("/{id}/tree")
    public TreeNodeDto tree(@PathVariable String id,
                            @RequestParam(defaultValue = "1") int qty,
                            @RequestParam(required = false) String recipeId) {
        return planner.dependencyTree(dataService.current(), id, qty, recipeId);
    }

    /**
     * 反向追溯：做这个产物需要什么等级的家园/设施/组件，以及环境与数值。
     */
    @GetMapping("/{id}/requirements")
    public ItemRequirementsDto requirements(@PathVariable String id) {
        return requirementsService.trace(id);
    }
}
