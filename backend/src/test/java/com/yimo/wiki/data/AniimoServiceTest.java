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
}
