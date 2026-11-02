package com.yimo.wiki.api;

import com.yimo.wiki.api.dto.ItemRequirementsDto;
import com.yimo.wiki.api.dto.StationDetailDto;
import com.yimo.wiki.api.dto.RecipeViewDto;
import com.yimo.wiki.data.GameDataService;
import com.yimo.wiki.domain.GameData;
import com.yimo.wiki.domain.Station;
import com.yimo.wiki.domain.StationLevel;
import com.yimo.wiki.graph.RequirementsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 追溯与设施查询：给产物反推前置条件，给设施查每级解锁。
 */
@RestController
@RequestMapping("/api/v1")
public class RequirementsController {

    private final RequirementsService requirementsService;
    private final GameDataService dataService;
    private final ItemQueryService queryService;

    public RequirementsController(RequirementsService requirementsService,
                                  GameDataService dataService,
                                  ItemQueryService queryService) {
        this.requirementsService = requirementsService;
        this.dataService = dataService;
        this.queryService = queryService;
    }

    /**
     * 反向追溯：做这个产物需要什么等级的家园/设施/组件，以及环境与数值。
     */
    @GetMapping("/items/{id}/requirements")
    public ItemRequirementsDto requirements(@PathVariable String id) {
        return requirementsService.trace(id);
    }

    /**
     * 设施详情：等级列表 + 每级解锁的配方与内容。
     */
    @GetMapping("/stations/{id}")
    public StationDetailDto station(@PathVariable String id) {
        GameData data = dataService.current();
        Station station = data.station(id).orElseThrow(() -> new ItemNotFoundException("没有这个设施：" + id));

        List<StationDetailDto.LevelDto> levels = station.levels().stream().map(level -> {
            List<RecipeViewDto> recipes = data.recipesOfStation(station.id()).stream()
                    .filter(r -> level.level().equals(r.stationLevel()))
                    .map(r -> queryService.toRecipeView(data, r))
                    .toList();
            return new StationDetailDto.LevelDto(
                    level.level(),
                    level.requiredHomeLevel(),
                    level.unlockText(),
                    level.environment(),
                    level.outputs(),
                    level.unlocks(),
                    recipes,
                    level.note()
            );
        }).toList();

        return new StationDetailDto(
                station.id(),
                station.name(),
                station.icon(),
                station.category(),
                station.subcategory(),
                station.description(),
                station.maxLevel(),
                levels
        );
    }

    /**
     * 全部设施列表（含组件）。
     */
    @GetMapping("/stations")
    public List<StationDetailDto> stations() {
        GameData data = dataService.current();
        return data.stations().stream().map(s -> station(s.id())).toList();
    }
}
