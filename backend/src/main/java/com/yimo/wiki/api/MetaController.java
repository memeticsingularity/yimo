package com.yimo.wiki.api;

import com.yimo.wiki.api.dto.MetaDto;
import com.yimo.wiki.config.YimoProperties;
import com.yimo.wiki.data.GameDataService;
import com.yimo.wiki.domain.GameData;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 元信息与开发期数据热重载。
 */
@RestController
@RequestMapping("/api/v1")
public class MetaController {

    private final GameDataService dataService;
    private final YimoProperties properties;

    public MetaController(GameDataService dataService, YimoProperties properties) {
        this.dataService = dataService;
        this.properties = properties;
    }

    @GetMapping("/meta")
    public MetaDto meta() {
        return toMeta(dataService.current());
    }

    /**
     * 改完 backend/data 下的 JSON 后调一下，无需重启后端。
     */
    @PostMapping("/admin/reload")
    public MetaDto reload() {
        if (!properties.allowReload()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "yimo.allow-reload=false，已禁用热重载");
        }
        return toMeta(dataService.reload());
    }

    private MetaDto toMeta(GameData data) {
        var stations = data.stations().stream()
                .map(station -> {
                    String unlock = station.levels().stream()
                            .reduce((a, b) -> b)
                            .map(l -> l.unlockText())
                            .orElse(null);
                    return new MetaDto.StationViewDto(
                            station.id(), station.name(), station.icon(), station.description(), unlock,
                            data.isCraftable(station.id()));
                })
                .toList();
        return new MetaDto(
                data.version(),
                data.updatedAt(),
                data.loadedAt(),
                data.items().size(),
                data.recipes().size(),
                data.stations().size(),
                data.categories().stream().toList(),
                data.sourceKinds().stream().toList(),
                stations,
                data.dataSources(),
                data.warnings()
        );
    }
}
