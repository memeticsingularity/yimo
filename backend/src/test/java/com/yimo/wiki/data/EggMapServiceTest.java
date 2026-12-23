package com.yimo.wiki.data;

import com.yimo.wiki.config.YimoProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EggMapServiceTest {

    private static EggMapService service() {
        Path dataDir = Path.of("data").toAbsolutePath().normalize();
        return new EggMapService(new YimoProperties(
                dataDir.toString(), false, List.of(), dataDir.resolve("local").toString()));
    }

    @Test
    @DisplayName("meta 只返回筛选信息与统计，不带地图明细")
    void metaHasCountsAndNoMaps() {
        JsonNode meta = service().meta();
        assertThat(meta.path("counts").path("currentMaps").asInt()).isEqualTo(35);
        assertThat(meta.path("counts").path("historicalMaps").asInt()).isEqualTo(7);
        assertThat(meta.path("counts").path("totalMaps").asInt()).isEqualTo(42);
        assertThat(meta.path("counts").path("totalPoints").asLong()).isEqualTo(7832L);
        assertThat(meta.path("counts").path("s2CurrentMaps").asInt()).isEqualTo(10);
        assertThat(meta.path("categories")).hasSize(9);
        assertThat(meta.path("difficultyOptions")).isNotEmpty();
        assertThat(meta.has("current")).isFalse();
        assertThat(meta.has("historical")).isFalse();
    }

    @Test
    @DisplayName("列表默认按 9 张分页，返回摘要且不含点位")
    void listReturnsPagedSummaries() {
        JsonNode page = service().list(null, null, null, null, null, null, 1, 9);
        assertThat(page.path("total").asInt()).isEqualTo(42);
        assertThat(page.path("totalPages").asInt()).isEqualTo(5);
        assertThat(page.path("scopeTotal").asInt()).isEqualTo(42);
        assertThat(page.path("items")).hasSize(9);

        JsonNode first = page.path("items").path(0);
        assertThat(first.path("code").asText()).isEqualTo("A31");
        assertThat(first.path("hasBoss").asBoolean()).isTrue();
        assertThat(first.has("points")).isFalse();
        assertThat(first.path("gatePoints").path("main").path("x").asDouble()).isGreaterThan(0);
        assertThat(first.path("gatePoints").path("sub").path("y").asDouble()).isGreaterThan(0);
        JsonNode route = first.path("bossRoutes").path("main");
        assertThat(route.path("shortTip").asText()).isNotBlank();
        assertThat(route.has("path")).isFalse();
        assertThat(route.has("steps")).isFalse();
    }

    @Test
    @DisplayName("服务端筛选：范围 / 难度 / 失落地宫 / 首领 / 方位")
    void filtersOnServer() {
        EggMapService service = service();
        assertThat(service.list("current", "main", "novice", null, "all", "all", 1, 9)
                .path("total").asInt()).isEqualTo(7);
        assertThat(service.list("all", "main", null, null, "s2", "all", 1, 9)
                .path("total").asInt()).isEqualTo(10);
        assertThat(service.list("all", "main", null, null, "all", "yes", 1, 9)
                .path("total").asInt()).isEqualTo(13);
        assertThat(service.list("all", "main", null, null, "all", "no", 1, 9)
                .path("total").asInt()).isEqualTo(29);
        assertThat(service.list("historical", "main", null, null, "all", "all", 1, 9)
                .path("total").asInt()).isEqualTo(7);
        assertThat(service.list("all", "main", null, "left", "all", "all", 1, 9)
                .path("total").asInt()).isEqualTo(14);
        // 视角换成副门后方位相反
        assertThat(service.list("all", "sub", null, "down", "all", "all", 1, 9)
                .path("total").asInt()).isGreaterThan(0);
    }

    @Test
    @DisplayName("详情才返回完整点位、旧版点位与首领路线折线")
    void detailReturnsFullMap() {
        EggMapService service = service();
        JsonNode a31 = service.findById("A31");
        assertThat(a31).isNotNull();
        assertThat(a31.path("points")).hasSize(278);
        assertThat(a31.path("legacy").path("points")).isNotEmpty();
        assertThat(a31.path("bossRoutes").path("main").path("path")).isNotEmpty();
        assertThat(a31.path("bossRoutes").path("sub").path("steps")).isNotEmpty();
        assertThat(service.findById("01").path("code").asText()).isEqualTo("A31");
        assertThat(service.findById("NOPE")).isNull();
    }

    @Test
    @DisplayName("非法筛选值与分页参数返回 400 语义的 IllegalArgumentException")
    void rejectsInvalidParameters() {
        EggMapService service = service();
        assertThatThrownBy(() -> service.list("yesterday", null, null, null, null, null, 1, 9))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.list(null, null, "impossible", null, null, null, 1, 9))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.list(null, null, null, null, null, null, 0, 9))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.list(null, null, null, null, null, null, 1, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
