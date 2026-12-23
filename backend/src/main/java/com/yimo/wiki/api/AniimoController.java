package com.yimo.wiki.api;

import com.yimo.wiki.data.AniimoService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * 伊莫图鉴（生物图鉴）模块。
 *
 * <ul>
 *   <li>{@code GET /api/creatures/meta}：筛选项、属性克制表、编号索引与统计</li>
 *   <li>{@code GET /api/creatures}：按条件筛选/排序/分页的生物或形态卡片</li>
 *   <li>{@code GET /api/creatures/{id}}：单只伊莫完整资料（技能、装备、研究等）</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/creatures")
public class AniimoController {

    private final AniimoService aniimoService;

    public AniimoController(AniimoService aniimoService) {
        this.aniimoService = aniimoService;
    }

    @GetMapping("/meta")
    public JsonNode meta() {
        return aniimoService.meta();
    }

    @GetMapping
    public JsonNode list(@RequestParam(required = false) String keyword,
                         @RequestParam(required = false) String album,
                         @RequestParam(required = false) String element,
                         @RequestParam(required = false) String role,
                         @RequestParam(required = false) String stage,
                         @RequestParam(required = false) String habitat,
                         @RequestParam(required = false) String form,
                         @RequestParam(required = false) Integer home,
                         @RequestParam(required = false) String traversal,
                         @RequestParam(required = false) String explore,
                         @RequestParam(required = false) String sortBy,
                         @RequestParam(required = false) String viewMode,
                         @RequestParam(defaultValue = "1") int page,
                         @RequestParam(defaultValue = "9") int pageSize) {
        return aniimoService.list(new AniimoService.Query(
                keyword, album, element, role, stage, habitat, form, home,
                traversal, explore, sortBy, viewMode, page, pageSize));
    }

    @GetMapping("/{id}")
    public JsonNode detail(@PathVariable String id) {
        JsonNode creature = aniimoService.findById(id);
        if (creature == null) {
            throw new ItemNotFoundException("没有这只伊莫：" + id);
        }
        return creature;
    }
}
