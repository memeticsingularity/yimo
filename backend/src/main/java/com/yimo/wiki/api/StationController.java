package com.yimo.wiki.api;

import com.yimo.wiki.api.dto.RecipeViewDto;
import com.yimo.wiki.api.dto.StationDetailDto;
import com.yimo.wiki.data.GameDataService;
import com.yimo.wiki.domain.GameData;
import com.yimo.wiki.domain.Station;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 设施（工作站）模块：列表与单设施每级解锁详情。
 */
@RestController
@RequestMapping("/api/stations")
public class StationController {

    private final GameDataService dataService;
    private final ItemQueryService queryService;

    public StationController(GameDataService dataService, ItemQueryService queryService) {
        this.dataService = dataService;
        this.queryService = queryService;
    }

    @GetMapping
    public List<StationDetailDto> stations() {
        GameData data = dataService.current();
        return data.stations().stream().map(station -> toDetail(data, station)).toList();
    }

    @GetMapping("/{id}")
    public StationDetailDto station(@PathVariable String id) {
        GameData data = dataService.current();
        Station station = data.station(id).orElseThrow(() -> new ItemNotFoundException("没有这个设施：" + id));
        return toDetail(data, station);
    }

    private StationDetailDto toDetail(GameData data, Station station) {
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
}
