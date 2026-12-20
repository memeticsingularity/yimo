package com.yimo.wiki.api;

import com.yimo.wiki.data.EggMapService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * 抢蛋大作战地图数据（当前轮换 / 历史地图 / 点位）。
 *
 * <p>数据量不大（约 1.6 MB），一次性整份返回，筛选在前端做。</p>
 */
@RestController
@RequestMapping("/api/v1/egg-maps")
public class EggMapController {

    private final EggMapService eggMapService;

    public EggMapController(EggMapService eggMapService) {
        this.eggMapService = eggMapService;
    }

    @GetMapping
    public JsonNode maps() {
        return eggMapService.current();
    }
}
