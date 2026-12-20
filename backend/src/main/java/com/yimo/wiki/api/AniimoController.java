package com.yimo.wiki.api;

import com.yimo.wiki.data.AniimoService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * 伊莫图鉴：139 只伊莫（342 个形态）的立绘、六维、技能、特性、进化、
 * 推荐装备、共鸣升星、研究手册以及 9×9 属性克制表。
 *
 * <p>列表页与详情弹层共用同一份整包数据（与抢蛋地图一致），筛选在前端即时完成；
 * 另外提供 {@code /{id}} 便于直接按编号取单只伊莫。</p>
 */
@RestController
@RequestMapping("/api/v1/aniimo")
public class AniimoController {

    private final AniimoService aniimoService;

    public AniimoController(AniimoService aniimoService) {
        this.aniimoService = aniimoService;
    }

    @GetMapping
    public JsonNode atlas() {
        return aniimoService.current();
    }

    @GetMapping("/{id}")
    public ResponseEntity<JsonNode> creature(@PathVariable String id) {
        JsonNode creature = aniimoService.findById(id);
        if (creature == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(creature);
    }
}
