package com.yimo.wiki.data;

import com.yimo.wiki.config.YimoProperties;
import com.yimo.wiki.support.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 「抢蛋大作战」地图数据。
 *
 * <p>数据由 {@code scripts/extract-egg-maps.mjs} 从千岛「伊莫图鉴」小程序包里导出，
 * 落在 {@code yimo.data-dir} 下的 {@code egg-maps.json}。它与配方数据分开装载：
 * 不进 {@link com.yimo.wiki.domain.GameData} 的配方图，按文件 mtime 缓存，
 * 改完文件刷新页面即可看到新数据（不用重启后端）。</p>
 *
 * <p>对外拆成三份视图：{@link #meta()} 只给筛选项与统计，{@link #list} 返回筛完的
 * 地图摘要（不含点位），{@link #findById} 才返回带完整点位的单张地图。</p>
 */
@Service
public class EggMapService {

    private static final Logger log = LoggerFactory.getLogger(EggMapService.class);
    private static final String FILE_NAME = "egg-maps.json";

    private static final String MAIN_GATE = "正门";
    private static final String SUB_GATE = "副门";
    private static final int MAX_PAGE_SIZE = 60;
    private static final Set<String> EXIT_CATS = Set.of("", "single", "singleBlocked", "double", "quad");
    private static final Set<String> EXIT_FORMS =
            Set.of("", "up", "down", "left", "right",
                    "up_down", "left_right", "up_left", "up_right", "down_left", "down_right");

    private final YimoProperties properties;
    private volatile Snapshot cache;

    public EggMapService(YimoProperties properties) {
        this.properties = properties;
    }

    public JsonNode current() {
        Path file = Path.of(properties.dataDir()).toAbsolutePath().normalize().resolve(FILE_NAME);
        try {
            if (Files.isRegularFile(file)) {
                FileTime modified = Files.getLastModifiedTime(file);
                Snapshot snapshot = cache;
                if (snapshot != null && modified.equals(snapshot.modified())) {
                    return snapshot.content();
                }
                JsonNode root = parse(Files.readString(file, StandardCharsets.UTF_8));
                cache = new Snapshot(modified, root);
                log.info("装载 {}（{}）", FILE_NAME, file);
                return root;
            }
            return loadFromClasspath();
        } catch (IOException e) {
            throw new DataLoadingException("读取 " + FILE_NAME + " 失败：" + e.getMessage(), e);
        }
    }

    /**
     * 列表页需要的静态信息：数据来源、筛选项、点位类别与统计数字。
     * 不包含地图本身，供首页、说明页与筛选条使用。
     */
    public JsonNode meta() {
        JsonNode root = current();
        ObjectNode out = Json.mapper().createObjectNode();
        copy(out, root, "schemaVersion", "source", "extractedAt",
                "difficultyOptions", "directionOptions", "categories");

        JsonNode current = root.path("current");
        JsonNode historical = root.path("historical");
        ObjectNode counts = out.putObject("counts");
        counts.put("currentMaps", current.size());
        counts.put("historicalMaps", historical.size());
        counts.put("totalMaps", current.size() + historical.size());
        counts.put("currentPoints", pointsOf(current));
        counts.put("historicalPoints", pointsOf(historical));
        counts.put("totalPoints", pointsOf(current) + pointsOf(historical));
        counts.put("s2CurrentMaps", countTide(current));
        return out;
    }

    /**
     * 地图列表：服务端筛选 + 分页，只返回卡片摘要（含门坐标与首领路线概要，不含点位）。
     *
     * @param scope      all / current / historical
     * @param gate       main / sub，同时决定出口方向按哪扇门的入口房间判定
     * @param difficulty 难度 value，空表示不限
     * @param exitCat    出口方向类别（单通/单禁/双通/四方厅），空表示不限
     * @param exitForm   出口形态（方向或组合编码），空表示不限
     * @param dungeon    all / s1 / s2
     * @param boss       all / yes / no
     */
    public JsonNode list(String scope, String gate, String difficulty, String exitCat, String exitForm,
                         String dungeon, String boss, int page, int pageSize) {
        JsonNode root = current();
        String scopeValue = blankTo(scope, "all").toLowerCase(Locale.ROOT);
        String gateValue = blankTo(gate, "main").toLowerCase(Locale.ROOT);
        String difficultyValue = blankTo(difficulty, "");
        String exitCatValue = blankTo(exitCat, "");
        String exitFormValue = blankTo(exitForm, "");
        String dungeonValue = blankTo(dungeon, "all").toLowerCase(Locale.ROOT);
        String bossValue = blankTo(boss, "all").toLowerCase(Locale.ROOT);

        requireOneOf("scope", scopeValue, Set.of("all", "current", "historical"));
        requireOneOf("gate", gateValue, Set.of("main", "sub"));
        requireOneOf("dungeon", dungeonValue, Set.of("all", "s1", "s2"));
        requireOneOf("boss", bossValue, Set.of("all", "yes", "no"));
        requireOneOf("exitCat", exitCatValue, EXIT_CATS);
        requireOneOf("exitForm", exitFormValue, EXIT_FORMS);
        requireOption("difficulty", difficultyValue, optionValues(root.path("difficultyOptions")));
        if (page < 1) {
            throw new IllegalArgumentException("page 必须从 1 开始");
        }
        if (pageSize < 1) {
            throw new IllegalArgumentException("pageSize 必须大于 0");
        }
        int size = Math.min(pageSize, MAX_PAGE_SIZE);

        List<JsonNode> source = sourceMaps(root, scopeValue);
        Filters active = new Filters(gateValue, difficultyValue, exitCatValue, exitFormValue,
                dungeonValue, bossValue);
        List<JsonNode> matched = new ArrayList<>();
        for (JsonNode map : source) {
            if (matches(map, active)) {
                matched.add(map);
            }
        }

        int total = matched.size();
        int totalPages = Math.max(1, (int) Math.ceil(total / (double) size));
        int from = Math.min(total, (page - 1) * size);
        int to = Math.min(total, from + size);

        ObjectNode out = Json.mapper().createObjectNode();
        out.put("page", page);
        out.put("pageSize", size);
        out.put("total", total);
        out.put("totalPages", totalPages);
        out.put("scopeTotal", source.size());
        out.set("facets", facets(root, scopeValue, source, active));
        ArrayNode items = out.putArray("items");
        for (int i = from; i < to; i++) {
            items.add(summary(matched.get(i)));
        }
        return out;
    }

    /** 除 scope 外全部筛选条件的快照，用于命中判断与分面计数。 */
    private record Filters(String gate, String difficulty, String exitCat, String exitForm,
                           String dungeon, String boss) {
    }

    private static boolean matches(JsonNode map, Filters f) {
        if (!f.difficulty().isEmpty() && !containsText(map.path("difficulties"), f.difficulty())) {
            return false;
        }
        if (!f.exitCat().isEmpty()) {
            JsonNode exit = map.path("gateExits").path(f.gate());
            if (!f.exitCat().equals(exit.path("cat").asText(""))) {
                return false;
            }
            if (!f.exitForm().isEmpty() && !f.exitForm().equals(exit.path("form").asText(""))) {
                return false;
            }
        }
        if (!"all".equals(f.dungeon()) && !dungeonSeason(map).equals(f.dungeon())) {
            return false;
        }
        if ("yes".equals(f.boss()) && !hasBoss(map)) {
            return false;
        }
        return !"no".equals(f.boss()) || !hasBoss(map);
    }

    /**
     * 分面计数：对每个维度的每个选项，统计「其余条件不变、仅该维度换成此选项」的命中数。
     * 前端据此禁用（或隐藏）零命中的选项；exitForm 仅在出口类别选中时返回。
     */
    private ObjectNode facets(JsonNode root, String scope, List<JsonNode> source, Filters active) {
        ObjectNode facets = Json.mapper().createObjectNode();

        ObjectNode scopeF = facets.putObject("scope");
        for (String sv : List.of("all", "current", "historical")) {
            scopeF.put(sv, countMatching(sourceMaps(root, sv), active));
        }
        ObjectNode gateF = facets.putObject("gate");
        gateF.put("main", countMatching(source, new Filters("main", active.difficulty(), active.exitCat(),
                active.exitForm(), active.dungeon(), active.boss())));
        gateF.put("sub", countMatching(source, new Filters("sub", active.difficulty(), active.exitCat(),
                active.exitForm(), active.dungeon(), active.boss())));
        ObjectNode difficultyF = facets.putObject("difficulty");
        for (JsonNode option : root.path("difficultyOptions")) {
            String v = option.path("value").asText();
            if (!v.isEmpty()) {
                difficultyF.put(v, countMatching(source, new Filters(active.gate(), v, active.exitCat(),
                        active.exitForm(), active.dungeon(), active.boss())));
            }
        }
        ObjectNode exitCatF = facets.putObject("exitCat");
        for (String cat : List.of("single", "singleBlocked", "double", "quad")) {
            exitCatF.put(cat, countMatching(source, new Filters(active.gate(), active.difficulty(), cat, "",
                    active.dungeon(), active.boss())));
        }
        if (!active.exitCat().isEmpty()) {
            ObjectNode formF = facets.putObject("exitForm");
            for (String v : exitFormValues(active.exitCat())) {
                formF.put(v, countMatching(source, new Filters(active.gate(), active.difficulty(),
                        active.exitCat(), v, active.dungeon(), active.boss())));
            }
        }
        ObjectNode dungeonF = facets.putObject("dungeon");
        dungeonF.put("s1", countMatching(source, new Filters(active.gate(), active.difficulty(), active.exitCat(),
                active.exitForm(), "s1", active.boss())));
        dungeonF.put("s2", countMatching(source, new Filters(active.gate(), active.difficulty(), active.exitCat(),
                active.exitForm(), "s2", active.boss())));
        ObjectNode bossF = facets.putObject("boss");
        bossF.put("yes", countMatching(source, new Filters(active.gate(), active.difficulty(), active.exitCat(),
                active.exitForm(), active.dungeon(), "yes")));
        bossF.put("no", countMatching(source, new Filters(active.gate(), active.difficulty(), active.exitCat(),
                active.exitForm(), active.dungeon(), "no")));
        return facets;
    }

    private static List<String> exitFormValues(String cat) {
        return switch (cat) {
            case "single", "singleBlocked" -> List.of("up", "right", "down", "left");
            case "double" -> List.of("up_down", "left_right", "up_left", "up_right", "down_left", "down_right");
            default -> List.of();
        };
    }

    private static long countMatching(List<JsonNode> source, Filters f) {
        long count = 0;
        for (JsonNode map : source) {
            if (matches(map, f)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 单张地图详情：包含完整点位、旧版点位与首领路线折线；找不到返回 null。
     * 支持按 {@code id}（如 01）或 {@code code}（如 A31）查询。
     */
    public JsonNode findById(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        JsonNode root = current();
        for (String section : List.of("current", "historical")) {
            for (JsonNode map : root.path(section)) {
                if (id.equals(map.path("id").asText()) || id.equalsIgnoreCase(map.path("code").asText())) {
                    return map;
                }
            }
        }
        return null;
    }

    private List<JsonNode> sourceMaps(JsonNode root, String scope) {
        List<JsonNode> source = new ArrayList<>();
        if (!"historical".equals(scope)) {
            root.path("current").forEach(source::add);
        }
        if (!"current".equals(scope)) {
            root.path("historical").forEach(source::add);
        }
        return source;
    }

    private ObjectNode summary(JsonNode map) {
        ObjectNode out = Json.mapper().createObjectNode();
        copy(out, map, "id", "code", "status", "difficulties", "difficultyLabels",
                "doorDistance", "tide", "image", "pointCount");
        out.put("hasBoss", hasBoss(map));
        out.set("gatePoints", gatePoints(map));
        out.set("bossRoutes", bossRouteSummaries(map));
        return out;
    }

    private ObjectNode gatePoints(JsonNode map) {
        ObjectNode gates = Json.mapper().createObjectNode();
        for (String gate : List.of("main", "sub")) {
            JsonNode point = gatePoint(map, gate);
            if (point != null) {
                ObjectNode position = gates.putObject(gate);
                position.set("x", point.path("x"));
                position.set("y", point.path("y"));
            }
        }
        return gates;
    }

    private ObjectNode bossRouteSummaries(JsonNode map) {
        ObjectNode routes = Json.mapper().createObjectNode();
        JsonNode source = map.path("bossRoutes");
        if (source.isObject()) {
            for (String gate : List.of("main", "sub")) {
                JsonNode route = source.path(gate);
                if (route.isObject()) {
                    ObjectNode summary = routes.putObject(gate);
                    copy(summary, route, "gate", "distanceM", "otherDistanceM",
                            "closer", "tip", "entryDir", "shortTip");
                }
            }
        }
        return routes;
    }

    private JsonNode gatePoint(JsonNode map, String gate) {
        String category = "sub".equals(gate) ? SUB_GATE : MAIN_GATE;
        for (JsonNode point : map.path("points")) {
            if (category.equals(point.path("category").asText())) {
                return point;
            }
        }
        return null;
    }

    private static boolean hasBoss(JsonNode map) {
        for (JsonNode point : map.path("points")) {
            if ("首领".equals(point.path("category").asText())) {
                return true;
            }
        }
        return false;
    }

    private static String dungeonSeason(JsonNode map) {
        return map.path("tide").asBoolean(false) ? "s2" : "s1";
    }

    private long pointsOf(JsonNode maps) {
        long total = 0;
        for (JsonNode map : maps) {
            JsonNode count = map.path("pointCount");
            total += count.isNumber() ? count.asLong() : map.path("points").size();
        }
        return total;
    }

    private int countTide(JsonNode maps) {
        int count = 0;
        for (JsonNode map : maps) {
            if (map.path("tide").asBoolean(false)) {
                count++;
            }
        }
        return count;
    }

    private static boolean containsText(JsonNode array, String value) {
        for (JsonNode item : array) {
            if (value.equals(item.asText())) {
                return true;
            }
        }
        return false;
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

    private static void copy(ObjectNode target, JsonNode source, String... fields) {
        for (String field : fields) {
            if (source.has(field)) {
                target.set(field, source.get(field));
            }
        }
    }

    private JsonNode loadFromClasspath() {
        ClassPathResource resource = new ClassPathResource("data/" + FILE_NAME);
        if (!resource.exists()) {
            throw new DataLoadingException(
                    "找不到 " + FILE_NAME + "，请先运行 node scripts/extract-egg-maps.mjs");
        }
        try (InputStream in = resource.getInputStream()) {
            return parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new DataLoadingException("读取 classpath:/data/" + FILE_NAME + " 失败", e);
        }
    }

    private JsonNode parse(String text) {
        try {
            return Json.mapper().readTree(text);
        } catch (RuntimeException e) {
            throw new DataLoadingException(FILE_NAME + " JSON 解析失败：" + e.getMessage(), e);
        }
    }

    private record Snapshot(FileTime modified, JsonNode content) {
    }
}
