package com.yimo.wiki.api;

import com.yimo.wiki.api.dto.EggMapFiltersDto;
import com.yimo.wiki.data.EggMapService;
import com.yimo.wiki.data.LocalConfigService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 本机设置模块：每个设置资源对应一个明确的子路径，响应体就是该设置本身。
 *
 * <p>目前只有抢蛋地图筛选条件：{@code GET / PUT /api/settings/egg-map-filters}。
 * 数据仍保存在 {@code backend/local/settings.json}（gitignore，不进仓库）。</p>
 */
@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    private static final Set<String> SCOPES = Set.of("all", "current", "historical");
    private static final Set<String> GATES = Set.of("main", "sub");
    private static final Set<String> DUNGEONS = Set.of("all", "s1", "s2");
    private static final Set<String> BOSSES = Set.of("all", "yes", "no");
    private static final Set<String> EXIT_CATS = Set.of("", "single", "singleBlocked", "double", "quad");
    private static final Set<String> EXIT_FORMS =
            Set.of("", "up", "down", "left", "right",
                    "up_down", "left_right", "up_left", "up_right", "down_left", "down_right");

    private final LocalConfigService configService;
    private final EggMapService eggMapService;

    public SettingsController(LocalConfigService configService, EggMapService eggMapService) {
        this.configService = configService;
        this.eggMapService = eggMapService;
    }

    /** 读取抢蛋地图筛选条件；没有保存过时返回默认值。 */
    @GetMapping("/egg-map-filters")
    public EggMapFiltersDto eggMapFilters() {
        return toDto(configService.eggMapFilters());
    }

    /** 整份保存抢蛋地图筛选条件（幂等的 PUT），返回保存后的结果。 */
    @PutMapping("/egg-map-filters")
    public EggMapFiltersDto replaceEggMapFilters(@RequestBody EggMapFiltersDto body) {
        EggMapFiltersDto normalized = normalize(body);
        Map<String, Object> stored = new LinkedHashMap<>();
        stored.put("scope", normalized.scope());
        stored.put("gate", normalized.gate());
        stored.put("difficulty", normalized.difficulty());
        stored.put("exitCat", normalized.exitCat());
        stored.put("exitForm", normalized.exitForm());
        stored.put("dungeon", normalized.dungeon());
        stored.put("boss", normalized.boss());
        configService.replaceEggMapFilters(stored);
        return normalized;
    }

    private EggMapFiltersDto normalize(EggMapFiltersDto body) {
        if (body == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        String scope = blankTo(body.scope(), "all");
        String gate = blankTo(body.gate(), "main");
        String difficulty = blankTo(body.difficulty(), "");
        String exitCat = blankTo(body.exitCat(), "");
        String exitForm = blankTo(body.exitForm(), "");
        String dungeon = blankTo(body.dungeon(), "all");
        String boss = blankTo(body.boss(), "all");

        requireOneOf("scope", scope, SCOPES);
        requireOneOf("gate", gate, GATES);
        requireOneOf("dungeon", dungeon, DUNGEONS);
        requireOneOf("boss", boss, BOSSES);
        requireOneOf("exitCat", exitCat, EXIT_CATS);
        requireOneOf("exitForm", exitForm, EXIT_FORMS);
        JsonNode meta = eggMapService.meta();
        requireOption("difficulty", difficulty, optionValues(meta.path("difficultyOptions")));
        return new EggMapFiltersDto(scope, gate, difficulty, exitCat, exitForm, dungeon, boss);
    }

    private static EggMapFiltersDto toDto(Map<String, Object> stored) {
        return new EggMapFiltersDto(
                stringOr(stored.get("scope"), "all"),
                stringOr(stored.get("gate"), "main"),
                stringOr(stored.get("difficulty"), ""),
                stringOr(stored.get("exitCat"), ""),
                stringOr(stored.get("exitForm"), ""),
                stringOr(stored.get("dungeon"), "all"),
                stringOr(stored.get("boss"), "all")
        );
    }

    private static Set<String> optionValues(JsonNode options) {
        Set<String> values = new java.util.HashSet<>();
        for (JsonNode option : options) {
            values.add(option.path("value").asText());
        }
        return values;
    }

    private static void requireOneOf(String name, String value, Set<String> allowed) {
        if (!allowed.contains(value)) {
            throw new IllegalArgumentException(name + " 的取值不在允许范围：" + value);
        }
    }

    private static void requireOption(String name, String value, Set<String> allowed) {
        if (!value.isEmpty() && !allowed.contains(value)) {
            throw new IllegalArgumentException(name + " 的取值不在允许范围：" + value);
        }
    }

    private static String blankTo(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static String stringOr(Object value, String fallback) {
        return value instanceof String text ? text : fallback;
    }
}
