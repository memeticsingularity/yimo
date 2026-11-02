package com.yimo.wiki.api;

import com.yimo.wiki.api.dto.CraftPlanRequest;
import com.yimo.wiki.api.dto.PlanResultDto;
import com.yimo.wiki.data.GameDataService;
import com.yimo.wiki.graph.CraftPlanner;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 核心接口：告诉我做这个产物需要哪些东西。
 */
@RestController
@RequestMapping("/api/v1/craft")
public class CraftController {

    private final CraftPlanner planner;
    private final GameDataService dataService;

    public CraftController(CraftPlanner planner, GameDataService dataService) {
        this.planner = planner;
        this.dataService = dataService;
    }

    @PostMapping("/plan")
    public PlanResultDto plan(@Valid @RequestBody CraftPlanRequest request) {
        if (dataService.current().findItem(request.targetId()).isEmpty()) {
            throw new ItemNotFoundException("没有这个物品：" + request.targetId());
        }
        return planner.plan(dataService.current(), request);
    }
}
