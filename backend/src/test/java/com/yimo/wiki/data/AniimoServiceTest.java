package com.yimo.wiki.data;

import com.yimo.wiki.config.YimoProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AniimoServiceTest {

    @Test
    @DisplayName("仓库内的 aniimo.json 可正常装载：139 只伊莫 / 342 个形态，001 小炭犬字段完整")
    void loadsBundledAniimoAtlas() {
        Path dataDir = Path.of("data").toAbsolutePath().normalize();
        AniimoService service = new AniimoService(
                new YimoProperties(dataDir.toString(), false, List.of(), dataDir.resolve("local").toString()));

        JsonNode atlas = service.current();
        assertThat(atlas.path("stats").path("speciesCount").asInt()).isEqualTo(139);
        assertThat(atlas.path("stats").path("formCount").asInt()).isEqualTo(342);
        assertThat(atlas.path("elements")).hasSize(9);
        assertThat(atlas.path("typeChart").path("matrix").path("火").path("草").asDouble()).isGreaterThan(1.0);

        JsonNode emberpup = service.findById("001");
        assertThat(emberpup).isNotNull();
        assertThat(emberpup.path("name").asText()).isEqualTo("小炭犬");
        assertThat(emberpup.path("totalStats").asInt()).isEqualTo(382);
        assertThat(emberpup.path("forms")).hasSize(3);
        List<String> strongAgainst = emberpup.path("typeMatchup").path("strongAgainst").valueStream()
                .map(JsonNode::asText)
                .toList();
        assertThat(strongAgainst).contains("草", "冰");

        JsonNode steamTurtle = service.findById("10007291");
        assertThat(steamTurtle).isNotNull();
        assertThat(steamTurtle.path("name").asText()).isEqualTo("火汽龟");
        assertThat(steamTurtle.path("dexNumber").asText()).isEqualTo("121");
        assertThat(steamTurtle.path("ecologyObservations")).hasSize(3);
        assertThat(steamTurtle.path("forms").path(0).path("recommendedEquipment").path(0).path("name").asText())
                .isEqualTo("蕴灵之羽");

        // 地图册与赛季解耦：怪盗蝠栖息在潮音群岛地图册，但活动典藏与虹光形态属于 S1（逐风启程）
        JsonNode phantomBat = service.findById("1044400");
        assertThat(phantomBat.path("album").asText()).isEqualTo("潮音群岛");
        assertThat(phantomBat.path("seasonCollection").asText()).isEqualTo("S1");
        assertThat(phantomBat.path("hasPrismana").asBoolean()).isTrue();
        assertThat(steamTurtle.path("seasonCollection").isNull()).isTrue();

        // 狱魂狼虹光形态的家园技能与客户端一致：暗 4 级 / 搬运 4 级 / 火 3 级，且全部 342 个形态均有家园技能
        assertThat(atlas.path("homeAbilities")).hasSize(13);
        for (JsonNode creature : atlas.path("creatures")) {
            for (JsonNode form : creature.path("forms")) {
                assertThat(form.path("homes").isEmpty()).isFalse();
            }
        }
        JsonNode hellWolfPrismana = phantomBat.path("forms"); // 占位避免误改上行
        JsonNode wolf = service.findById("004").path("forms");
        for (JsonNode form : wolf) {
            if ("虹光形态".equals(form.path("name").asText())) {
                assertThat(form.path("homes").path(0).path("name").asText()).isEqualTo("暗");
                assertThat(form.path("homes").path(0).path("level").asInt()).isEqualTo(4);
                assertThat(form.path("homes").path(1).path("name").asText()).isEqualTo("搬运");
                assertThat(form.path("homes").path(2).path("level").asInt()).isEqualTo(3);
            }
        }
        assertThat(atlas.path("traversalAbilities")).hasSize(3);
        JsonNode iris = service.findById("1021300");
        assertThat(iris.path("forms").path(0).path("traversalSkills").path(0).path("id").asText()).isEqualTo("fly");
        assertThat(iris.path("forms").path(0).path("traversalSkills").path(0).path("level").asInt()).isEqualTo(3);
        assertThat(service.findById("999999")).isNull();
    }

    @Test
    @DisplayName("自定义目录缺少 aniimo.json 时回落到 classpath 资源")
    void fallsBackToClasspath(@TempDir Path dir) {
        AniimoService service = new AniimoService(
                new YimoProperties(dir.toString(), false, List.of(), dir.resolve("local").toString()));
        assertThat(service.current().path("creatures").isArray()).isTrue();
        assertThat(Files.exists(dir.resolve("aniimo.json"))).isFalse();
    }

    @Test
    @DisplayName("meta 提供筛选项、编号索引与满级比例尺，不带完整生物列表")
    void metaProvidesFilterOptionsWithoutCreatures() {
        AniimoService service = service();
        JsonNode meta = service.meta();
        assertThat(meta.path("stats").path("speciesCount").asInt()).isEqualTo(139);
        assertThat(meta.path("stats").path("formCount").asInt()).isEqualTo(342);
        assertThat(meta.path("elements")).hasSize(9);
        assertThat(meta.path("creatureIndex")).hasSize(139);
        assertThat(meta.path("maxStatsValue").asInt()).isGreaterThan(120);
        assertThat(meta.path("homeMaxByName").path("制香").asInt()).isEqualTo(3);
        assertThat(meta.path("traversalMaxByName").path("攀爬").asInt()).isEqualTo(3);
        assertThat(meta.has("creatures")).isFalse();
        assertThat(meta.has("equipment")).isFalse();
    }

    @Test
    @DisplayName("列表默认分页只返回卡片摘要，不含技能/装备/研究等详情字段")
    void listReturnsPagedSummaries() {
        AniimoService service = service();
        JsonNode page = service.list(query().page(1).pageSize(9).build());
        assertThat(page.path("viewMode").asText()).isEqualTo("species");
        assertThat(page.path("total").asInt()).isEqualTo(139);
        assertThat(page.path("totalPages").asInt()).isEqualTo(16);
        assertThat(page.path("items")).hasSize(9);

        JsonNode first = page.path("items").path(0);
        assertThat(first.path("creature").path("id").asText()).isEqualTo("001");
        assertThat(first.path("creature").path("name").asText()).isEqualTo("小炭犬");
        assertThat(first.path("creature").path("forms")).hasSize(3);
        assertThat(first.path("form").path("image").asText()).isNotBlank();
        assertThat(first.path("form").has("skills")).isFalse();
        assertThat(first.path("form").has("recommendedEquipment")).isFalse();
        assertThat(first.path("creature").has("evolutions")).isFalse();
        assertThat(first.path("creature").has("ecologyObservations")).isFalse();
    }

    @Test
    @DisplayName("服务端筛选：关键字 / 属性 / 形态模式 / 家园排序")
    void filtersAndSortsOnServer() {
        AniimoService service = service();
        assertThat(service.list(query().keyword("小炭犬").build()).path("total").asInt()).isEqualTo(1);

        JsonNode page = service.list(query().element("火").pageSize(30).build());
        assertThat(page.path("total").asInt()).isGreaterThan(0);
        for (JsonNode item : page.path("items")) {
            boolean hasFire = false;
            for (JsonNode form : item.path("creature").path("forms")) {
                for (JsonNode element : form.path("elements")) {
                    hasFire |= "火".equals(element.asText());
                }
            }
            assertThat(hasFire).isTrue();
        }

        JsonNode forms = service.list(query().viewMode("forms").pageSize(20).build());
        assertThat(forms.path("viewMode").asText()).isEqualTo("forms");
        assertThat(forms.path("total").asInt()).isEqualTo(342);
        assertThat(forms.path("items")).hasSize(20);
        assertThat(forms.path("items").path(0).path("key").asText()).contains(":");

        JsonNode homeSorted = service.list(query().home(1000).sortBy("homeLevel").pageSize(10).build());
        assertThat(homeSorted.path("total").asInt()).isGreaterThan(0);
        int previous = Integer.MAX_VALUE;
        for (JsonNode item : homeSorted.path("items")) {
            int maxLevel = 0;
            for (JsonNode form : item.path("creature").path("forms")) {
                for (JsonNode home : form.path("homes")) {
                    if (home.path("id").asInt() == 1000) {
                        maxLevel = Math.max(maxLevel, home.path("level").asInt());
                    }
                }
            }
            assertThat(maxLevel).isLessThanOrEqualTo(previous);
            previous = maxLevel;
        }
    }

    @Test
    @DisplayName("非法筛选参数返回 IllegalArgumentException")
    void rejectsInvalidQuery() {
        AniimoService service = service();
        assertThatThrownBy(() -> service.list(query().album("月球").build()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.list(query().viewMode("cards").build()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.list(query().sortBy("homeLevel").build()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.list(query().page(0).build()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static AniimoService service() {
        Path dataDir = Path.of("data").toAbsolutePath().normalize();
        return new AniimoService(new YimoProperties(
                dataDir.toString(), false, List.of(), dataDir.resolve("local").toString()));
    }

    private static QueryBuilder query() {
        return new QueryBuilder();
    }

    /** 测试用的小构造器，避免每个用例写一长串 null。 */
    private static final class QueryBuilder {
        private String keyword;
        private String album;
        private String element;
        private String role;
        private String stage;
        private String habitat;
        private String form;
        private Integer home;
        private String traversal;
        private String explore;
        private String sortBy;
        private String viewMode;
        private int page = 1;
        private int pageSize = 9;

        QueryBuilder keyword(String value) { this.keyword = value; return this; }
        QueryBuilder album(String value) { this.album = value; return this; }
        QueryBuilder element(String value) { this.element = value; return this; }
        QueryBuilder home(Integer value) { this.home = value; return this; }
        QueryBuilder sortBy(String value) { this.sortBy = value; return this; }
        QueryBuilder viewMode(String value) { this.viewMode = value; return this; }
        QueryBuilder page(int value) { this.page = value; return this; }
        QueryBuilder pageSize(int value) { this.pageSize = value; return this; }

        AniimoService.Query build() {
            return new AniimoService.Query(keyword, album, element, role, stage, habitat, form,
                    home, traversal, explore, sortBy, viewMode, page, pageSize);
        }
    }
}
