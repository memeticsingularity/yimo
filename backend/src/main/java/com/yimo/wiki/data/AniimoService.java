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
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 「伊莫图鉴」生物资料数据。
 *
 * <p>由 {@code scripts/extract-aniimo.mjs} 从千岛「伊莫图鉴」小程序包导出到
 * {@code yimo.data-dir} 下的 {@code aniimo.json}。与 {@link EggMapService} 一样
 * 独立于配方图装载，按文件 mtime 缓存，重新导出后刷新页面即可生效。</p>
 *
 * <p>对外拆成三份视图：{@link #meta()} 给筛选项与统计，{@link #list(Query)} 做服务端
 * 筛选/排序/分页并只返回卡片摘要，{@link #findById(String)} 才返回完整详情。</p>
 */
@Service
public class AniimoService {

    private static final Logger log = LoggerFactory.getLogger(AniimoService.class);
    private static final String FILE_NAME = "aniimo.json";

    private static final Set<String> ALBUMS = Set.of(
            "", "风吻平原", "潮音群岛", "prismana", "prismana-S1", "prismana-S2", "event-S1", "event-S2");
    private static final Set<String> SORTS = Set.of(
            "number", "stats", "forms", "homeLevel", "traversalLevel");
    private static final Set<String> VIEW_MODES = Set.of("species", "forms");
    private static final int MAX_PAGE_SIZE = 200;
    private static final int MAX_KEYWORD_LENGTH = 100;

    private final YimoProperties properties;
    private volatile Snapshot cache;

    public AniimoService(YimoProperties properties) {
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
     * 图鉴元信息：筛选项、属性克制表、统计数字，以及详情页需要的轻量索引
     * （各形态最高单项属性、各技能满级、伊莫编号索引）。
     */
    public JsonNode meta() {
        JsonNode root = current();
        ObjectNode out = Json.mapper().createObjectNode();
        copy(out, root, "schemaVersion", "source", "stats", "stages", "formNames", "maxHomeLevel",
                "habitats", "elements", "roles", "homeAbilities", "traversalAbilities",
                "explorationSkillNames", "seasons", "typeChart");

        int maxStats = 120;
        ObjectNode homeMax = Json.mapper().createObjectNode();
        ObjectNode traversalMax = Json.mapper().createObjectNode();
        ArrayNode index = out.putArray("creatureIndex");
        for (JsonNode creature : root.path("creatures")) {
            ObjectNode entry = index.addObject();
            entry.put("id", text(creature, "id"));
            entry.put("dexNumber", text(creature, "dexNumber"));
            entry.put("name", text(creature, "name"));
            entry.put("defaultFormKey", text(creature, "defaultFormKey"));
            entry.put("sortOrder", creature.path("sortOrder").asInt());
            for (JsonNode form : creature.path("forms")) {
                for (var property : form.path("stats").properties()) {
                    int value = property.getValue().asInt();
                    if (value > maxStats && value <= 200) {
                        maxStats = value;
                    }
                }
                for (JsonNode home : form.path("homes")) {
                    String name = text(home, "name");
                    if (!name.isEmpty()) {
                        int level = home.path("level").asInt();
                        if (!homeMax.has(name) || level > homeMax.path(name).asInt()) {
                            homeMax.put(name, level);
                        }
                    }
                }
                for (JsonNode skill : form.path("traversalSkills")) {
                    String name = text(skill, "name");
                    if (!name.isEmpty()) {
                        int level = skill.path("level").asInt();
                        if (!traversalMax.has(name) || level > traversalMax.path(name).asInt()) {
                            traversalMax.put(name, level);
                        }
                    }
                }
            }
        }
        out.put("maxStatsValue", maxStats);
        out.set("homeMaxByName", homeMax);
        out.set("traversalMaxByName", traversalMax);
        return out;
    }

    /** 按图鉴编号（如 001）查找单只伊莫的完整资料；找不到返回 null。 */
    public JsonNode findById(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        for (JsonNode creature : current().path("creatures")) {
            if (id.equals(creature.path("id").asText())) {
                return creature;
            }
        }
        return null;
    }

    /**
     * 图鉴列表：服务端筛选、排序与分页，只返回卡片摘要。
     *
     * <p>{@code viewMode=species} 按伊莫返回（含全部形态摘要供卡片轮播）；
     * {@code viewMode=forms} 按形态返回，每个形态一张卡片。</p>
     */
    public JsonNode list(Query query) {
        JsonNode root = current();
        String keyword = query.keyword() == null ? "" : query.keyword().trim().toLowerCase(Locale.ROOT);
        String album = blankTo(query.album(), "");
        String element = blankTo(query.element(), "");
        String role = blankTo(query.role(), "");
        String stage = blankTo(query.stage(), "");
        String habitat = blankTo(query.habitat(), "");
        String form = blankTo(query.form(), "");
        String traversal = blankTo(query.traversal(), "");
        String explore = blankTo(query.explore(), "");
        String sortBy = blankTo(query.sortBy(), "number");
        String viewMode = blankTo(query.viewMode(), "species").toLowerCase(Locale.ROOT);
        int page = Math.max(1, query.page());
        if (query.page() < 1) {
            throw new IllegalArgumentException("page 必须从 1 开始");
        }
        if (query.pageSize() < 1) {
            throw new IllegalArgumentException("pageSize 必须大于 0");
        }
        int pageSize = Math.min(query.pageSize(), MAX_PAGE_SIZE);
        if (keyword.length() > MAX_KEYWORD_LENGTH) {
            throw new IllegalArgumentException("keyword 不能超过 " + MAX_KEYWORD_LENGTH + " 个字符");
        }
        if (!ALBUMS.contains(album)) {
            throw new IllegalArgumentException("album 的取值不在允许范围：" + album);
        }
        if (!SORTS.contains(sortBy)) {
            throw new IllegalArgumentException("sortBy 的取值不在允许范围：" + sortBy);
        }
        if (!VIEW_MODES.contains(viewMode)) {
            throw new IllegalArgumentException("viewMode 只能是 species / forms");
        }
        requireOption("element", element, nameValues(root.path("elements")));
        requireOption("role", role, nameValues(root.path("roles")));
        requireOption("stage", stage, stringValues(root.path("stages")));
        requireOption("habitat", habitat, stringValues(root.path("habitats")));
        requireOption("form", form, stringValues(root.path("formNames")));
        requireOption("explore", explore, stringValues(root.path("explorationSkillNames")));
        requireOption("traversal", traversal, idValues(root.path("traversalAbilities")));
        int homeId = query.home() == null ? -1 : query.home();
        if (homeId >= 0 && !idValues(root.path("homeAbilities")).contains(String.valueOf(homeId))) {
            throw new IllegalArgumentException("home 的取值不在允许范围：" + homeId);
        }
        if ("homeLevel".equals(sortBy) && homeId < 0) {
            throw new IllegalArgumentException("按家园等级排序需要同时传 home");
        }
        if ("traversalLevel".equals(sortBy) && traversal.isEmpty()) {
            throw new IllegalArgumentException("按移动能力等级排序需要同时传 traversal");
        }

        ObjectNode out = Json.mapper().createObjectNode();
        out.put("viewMode", viewMode);
        out.put("page", page);
        out.put("pageSize", pageSize);

        if ("forms".equals(viewMode)) {
            List<FormEntry> entries = new ArrayList<>();
            for (JsonNode creature : root.path("creatures")) {
                if (!matchesCreature(creature, query, album, element, role, stage, habitat,
                        form, homeId, traversal, explore, keyword)) {
                    continue;
                }
                JsonNode forms = creature.path("forms");
                for (int i = 0; i < forms.size(); i++) {
                    JsonNode formNode = forms.get(i);
                    if (matchesForm(formNode, element, role, stage, habitat, form, homeId,
                            traversal, explore)) {
                        entries.add(new FormEntry(creature, formNode, i));
                    }
                }
            }
            sortForms(entries, sortBy, homeId, traversal);
            int total = entries.size();
            out.put("total", total);
            out.put("totalPages", totalPages(total, pageSize));
            ArrayNode items = out.putArray("items");
            int from = Math.min(total, (page - 1) * pageSize);
            int to = Math.min(total, from + pageSize);
            for (int i = from; i < to; i++) {
                FormEntry entry = entries.get(i);
                ObjectNode item = items.addObject();
                item.put("key", entry.creature().path("id").asText() + ":" + entry.form().path("key").asText());
                item.set("creature", creatureSummary(entry.creature()));
                item.set("form", formSummary(entry.form()));
                item.put("formIndex", entry.formIndex());
                item.put("multi", false);
            }
            return out;
        }

        List<JsonNode> matched = new ArrayList<>();
        for (JsonNode creature : root.path("creatures")) {
            if (matchesCreature(creature, query, album, element, role, stage, habitat,
                    form, homeId, traversal, explore, keyword)) {
                matched.add(creature);
            }
        }
        sortCreatures(matched, sortBy, homeId, traversal);
        int total = matched.size();
        out.put("total", total);
        out.put("totalPages", totalPages(total, pageSize));
        ArrayNode items = out.putArray("items");
        int from = Math.min(total, (page - 1) * pageSize);
        int to = Math.min(total, from + pageSize);
        for (int i = from; i < to; i++) {
            JsonNode creature = matched.get(i);
            JsonNode forms = creature.path("forms");
            int formIndex = formIndexFor(forms, form);
            ObjectNode item = items.addObject();
            item.put("key", creature.path("id").asText());
            item.set("creature", creatureSummary(creature));
            if (forms.isEmpty()) {
                item.put("formIndex", 0);
                item.put("multi", false);
            } else {
                item.set("form", formSummary(forms.get(formIndex)));
                item.put("formIndex", formIndex);
                item.put("multi", forms.size() > 1);
            }
        }
        return out;
    }

    private boolean matchesCreature(JsonNode creature, Query query, String album, String element,
                                    String role, String stage, String habitat, String form,
                                    int homeId, String traversal, String explore, String keyword) {
        if (!matchesAlbum(creature, album)) {
            return false;
        }
        if (!element.isEmpty() && !anyForm(creature, f -> containsText(f.path("elements"), element))) {
            return false;
        }
        if (!role.isEmpty() && !anyForm(creature, f -> containsText(f.path("roles"), role))) {
            return false;
        }
        if (!stage.isEmpty() && !anyForm(creature, f -> stage.equals(text(f, "stage")))) {
            return false;
        }
        if (!habitat.isEmpty() && !containsText(creature.path("habitats"), habitat)) {
            return false;
        }
        if (!form.isEmpty() && !anyForm(creature, f -> form.equals(text(f, "name")))) {
            return false;
        }
        if (homeId >= 0 && !anyForm(creature, f -> hasHome(f, homeId))) {
            return false;
        }
        if (!traversal.isEmpty() && !anyForm(creature, f -> hasTraversal(f, traversal))) {
            return false;
        }
        if (!explore.isEmpty() && !anyForm(creature, f -> hasExploration(f, explore))) {
            return false;
        }
        return keyword.isEmpty() || haystack(creature).contains(keyword);
    }

    private boolean matchesForm(JsonNode form, String element, String role, String stage,
                                String habitat, String formName, int homeId,
                                String traversal, String explore) {
        if (!element.isEmpty() && !containsText(form.path("elements"), element)) {
            return false;
        }
        if (!role.isEmpty() && !containsText(form.path("roles"), role)) {
            return false;
        }
        if (!stage.isEmpty() && !stage.equals(text(form, "stage"))) {
            return false;
        }
        if (!habitat.isEmpty() && !containsText(form.path("habitats"), habitat)) {
            return false;
        }
        if (!formName.isEmpty() && !formName.equals(text(form, "name"))) {
            return false;
        }
        if (homeId >= 0 && !hasHome(form, homeId)) {
            return false;
        }
        if (!traversal.isEmpty() && !hasTraversal(form, traversal)) {
            return false;
        }
        return explore.isEmpty() || hasExploration(form, explore);
    }

    private boolean matchesAlbum(JsonNode creature, String album) {
        if (album.isEmpty()) {
            return true;
        }
        return switch (album) {
            case "prismana" -> creature.path("hasPrismana").asBoolean(false);
            case "prismana-S1" -> containsText(creature.path("prismanaSeasons"), "S1");
            case "prismana-S2" -> containsText(creature.path("prismanaSeasons"), "S2");
            case "event-S1" -> "S1".equals(text(creature, "seasonCollection"));
            case "event-S2" -> "S2".equals(text(creature, "seasonCollection"));
            default -> album.equals(text(creature, "album"));
        };
    }

    private boolean anyForm(JsonNode creature, Predicate<JsonNode> predicate) {
        for (JsonNode form : creature.path("forms")) {
            if (predicate.test(form)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasHome(JsonNode form, int homeId) {
        for (JsonNode home : form.path("homes")) {
            if (home.path("id").asInt(-1) == homeId) {
                return true;
            }
        }
        return false;
    }

    private boolean hasTraversal(JsonNode form, String id) {
        for (JsonNode skill : form.path("traversalSkills")) {
            if (id.equals(text(skill, "id"))) {
                return true;
            }
        }
        return false;
    }

    private boolean hasExploration(JsonNode form, String name) {
        for (JsonNode skill : form.path("explorationSkills")) {
            if (name.equals(text(skill, "name"))) {
                return true;
            }
        }
        return false;
    }

    private String haystack(JsonNode creature) {
        StringBuilder sb = new StringBuilder();
        append(sb, creature.path("id"));
        append(sb, creature.path("dexNumber"));
        append(sb, creature.path("name"));
        appendStrings(sb, creature.path("aliases"));
        appendStrings(sb, creature.path("habitats"));
        for (JsonNode form : creature.path("forms")) {
            append(sb, form.path("name"));
            for (JsonNode skill : form.path("skills")) {
                append(sb, skill.path("name"));
            }
            for (JsonNode trait : form.path("traits")) {
                append(sb, trait.path("name"));
            }
            for (JsonNode home : form.path("homes")) {
                append(sb, home.path("name"));
            }
            appendStrings(sb, form.path("recommendedStats"));
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    private void sortCreatures(List<JsonNode> list, String sortBy, int homeId, String traversal) {
        Comparator<JsonNode> comparator = switch (sortBy) {
            case "stats" -> Comparator.comparingInt((JsonNode c) -> c.path("totalStats").asInt()).reversed();
            case "forms" -> Comparator.comparingInt((JsonNode c) -> c.path("formCount").asInt()).reversed();
            case "homeLevel" -> Comparator.comparingInt((JsonNode c) -> maxHomeLevel(c, homeId)).reversed();
            case "traversalLevel" -> Comparator.comparingInt((JsonNode c) -> maxTraversalLevel(c, traversal)).reversed();
            default -> Comparator.comparingInt(c -> c.path("sortOrder").asInt());
        };
        if (!"number".equals(sortBy)) {
            comparator = comparator.thenComparingInt(c -> c.path("sortOrder").asInt());
        }
        list.sort(comparator.thenComparing(c -> text(c, "id")));
    }

    private void sortForms(List<FormEntry> list, String sortBy, int homeId, String traversal) {
        Comparator<FormEntry> comparator = switch (sortBy) {
            case "stats" -> Comparator.comparingInt((FormEntry e) -> e.form().path("totalStats").asInt()).reversed();
            case "forms" -> Comparator.comparingInt((FormEntry e) -> e.creature().path("formCount").asInt()).reversed();
            case "homeLevel" -> Comparator.comparingInt((FormEntry e) -> homeLevelOf(e.form(), homeId)).reversed();
            case "traversalLevel" -> Comparator.comparingInt((FormEntry e) -> traversalLevelOf(e.form(), traversal)).reversed();
            default -> Comparator.comparingInt(e -> e.creature().path("sortOrder").asInt());
        };
        if (!"number".equals(sortBy)) {
            comparator = comparator.thenComparingInt(e -> e.creature().path("sortOrder").asInt());
        }
        list.sort(comparator.thenComparingInt(FormEntry::formIndex));
    }

    private int maxHomeLevel(JsonNode creature, int homeId) {
        int max = 0;
        for (JsonNode form : creature.path("forms")) {
            max = Math.max(max, homeLevelOf(form, homeId));
        }
        return max;
    }

    private int maxTraversalLevel(JsonNode creature, String traversal) {
        int max = 0;
        for (JsonNode form : creature.path("forms")) {
            max = Math.max(max, traversalLevelOf(form, traversal));
        }
        return max;
    }

    private int homeLevelOf(JsonNode form, int homeId) {
        for (JsonNode home : form.path("homes")) {
            if (home.path("id").asInt(-1) == homeId) {
                return home.path("level").asInt();
            }
        }
        return 0;
    }

    private int traversalLevelOf(JsonNode form, String traversal) {
        for (JsonNode skill : form.path("traversalSkills")) {
            if (traversal.equals(text(skill, "id"))) {
                return skill.path("level").asInt();
            }
        }
        return 0;
    }

    private int formIndexFor(JsonNode forms, String formName) {
        if (formName.isEmpty()) {
            return 0;
        }
        for (int i = 0; i < forms.size(); i++) {
            if (formName.equals(text(forms.get(i), "name"))) {
                return i;
            }
        }
        return 0;
    }

    private ObjectNode creatureSummary(JsonNode creature) {
        ObjectNode out = Json.mapper().createObjectNode();
        copy(out, creature, "id", "dexNumber", "album", "hasPrismana", "prismanaSeasons",
                "seasonCollection", "seasonEventTitle", "sortOrder", "name", "stage", "elements",
                "roles", "defaultFormKey", "formCount", "totalStats", "image", "head", "habitats");
        ArrayNode forms = out.putArray("forms");
        for (JsonNode form : creature.path("forms")) {
            forms.add(formSummary(form));
        }
        return out;
    }

    /** 卡片只需要立绘、属性/定位、家园与移动能力；技能、装备、研究等详情字段走详情接口。 */
    private ObjectNode formSummary(JsonNode form) {
        ObjectNode out = Json.mapper().createObjectNode();
        copy(out, form, "key", "name", "image", "elements", "roles", "stage",
                "homes", "traversalSkills", "habitats");
        return out;
    }

    private int totalPages(int total, int pageSize) {
        return Math.max(1, (int) Math.ceil(total / (double) pageSize));
    }

    private static boolean containsText(JsonNode array, String value) {
        for (JsonNode item : array) {
            if (value.equals(item.asText())) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> stringValues(JsonNode array) {
        Set<String> values = new HashSet<>();
        for (JsonNode item : array) {
            values.add(item.asText());
        }
        return values;
    }

    private static Set<String> nameValues(JsonNode array) {
        Set<String> values = new HashSet<>();
        for (JsonNode item : array) {
            values.add(text(item, "name"));
        }
        return values;
    }

    private static Set<String> idValues(JsonNode array) {
        Set<String> values = new HashSet<>();
        for (JsonNode item : array) {
            values.add(text(item, "id"));
        }
        return values;
    }

    private static void requireOption(String name, String value, Set<String> allowed) {
        if (!value.isEmpty() && !allowed.contains(value)) {
            throw new IllegalArgumentException(name + " 的取值不在允许范围：" + value);
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? "" : value.asText();
    }

    private static String blankTo(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static void append(StringBuilder sb, JsonNode node) {
        if (node != null && !node.isMissingNode() && !node.isNull() && !node.isObject() && !node.isArray()) {
            sb.append(node.asText()).append(' ');
        }
    }

    private static void appendStrings(StringBuilder sb, JsonNode array) {
        for (JsonNode item : array) {
            append(sb, item);
        }
    }

    private static void copy(ObjectNode target, JsonNode source, String... fields) {
        for (String field : fields) {
            if (source.has(field)) {
                target.set(field, source.get(field));
            }
        }
    }

    /** 列表查询参数；空字符串表示不筛选。 */
    public record Query(String keyword, String album, String element, String role, String stage,
                        String habitat, String form, Integer home, String traversal, String explore,
                        String sortBy, String viewMode, int page, int pageSize) {
    }

    private record FormEntry(JsonNode creature, JsonNode form, int formIndex) {
    }

    private JsonNode loadFromClasspath() {
        ClassPathResource resource = new ClassPathResource("data/" + FILE_NAME);
        if (!resource.exists()) {
            throw new DataLoadingException(
                    "找不到 " + FILE_NAME + "，请先运行 node scripts/extract-aniimo.mjs");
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
