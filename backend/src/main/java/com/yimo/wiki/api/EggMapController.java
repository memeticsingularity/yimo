package com.yimo.wiki.api;

import com.yimo.wiki.data.EggMapService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * 抢蛋大作战地图模块。
 *
 * <ul>
 *   <li>{@code GET /api/egg-maps/meta}：筛选项、类别与统计</li>
 *   <li>{@code GET /api/egg-maps}：按条件筛选并分页的地图摘要</li>
 *   <li>{@code GET /api/egg-maps/{id}}：单张地图完整点位与首领路线</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/egg-maps")
public class EggMapController {

    private final EggMapService eggMapService;

    public EggMapController(EggMapService eggMapService) {
        this.eggMapService = eggMapService;
    }

    @GetMapping("/meta")
    public JsonNode meta() {
        return eggMapService.meta();
    }

    @GetMapping
    public JsonNode list(@RequestParam(required = false) String scope,
                         @RequestParam(required = false) String gate,
                         @RequestParam(required = false) String difficulty,
                         @RequestParam(required = false) String exitCat,
                         @RequestParam(required = false) String exitForm,
                         @RequestParam(required = false) String dungeon,
                         @RequestParam(required = false) String boss,
                         @RequestParam(defaultValue = "1") int page,
                         @RequestParam(defaultValue = "9") int pageSize) {
        return eggMapService.list(scope, gate, difficulty, exitCat, exitForm, dungeon, boss, page, pageSize);
    }

    @GetMapping("/{id}")
    public ResponseEntity<JsonNode> detail(@PathVariable String id) {
        JsonNode map = eggMapService.findById(id);
        if (map == null) {
            throw new ItemNotFoundException("没有这张地图：" + id);
        }
        return ResponseEntity.ok(map);
    }
}
