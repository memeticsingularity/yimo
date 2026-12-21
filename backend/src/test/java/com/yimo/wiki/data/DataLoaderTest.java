package com.yimo.wiki.data;

import com.yimo.wiki.config.YimoProperties;
import com.yimo.wiki.domain.GameData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DataLoaderTest {

    private static YimoProperties props(String dataDir) {
        return new YimoProperties(dataDir, true, List.of("http://localhost:5201"), "./local");
    }

    @Test
    @DisplayName("多个 JSON 文件会被合并成一份数据")
    void mergesMultipleFiles(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("items.json"), """
                { "version": "1.0", "updatedAt": "2026-11-02",
                  "items": [
                    { "id": "sand", "name": "晶砂", "source": "gather", "tier": 1 },
                    { "id": "powder", "name": "晶砂粉", "source": "craft", "tier": 2 }
                  ] }
                """, StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("recipes.json"), """
                { "recipes": [
                    { "id": "recipe:powder", "output": { "itemId": "powder", "qty": 2 },
                      "ingredients": [{ "itemId": "sand", "qty": 3 }] }
                  ] }
                """, StandardCharsets.UTF_8);

        GameData data = new DataLoader(props(dir.toString())).load();

        assertThat(data.items()).hasSize(2);
        assertThat(data.recipes()).hasSize(1);
        assertThat(data.version()).isEqualTo("1.0");
        assertThat(data.producersOf("powder")).hasSize(1);
        assertThat(data.consumersOf("sand")).hasSize(1);
        assertThat(data.isCraftable("powder")).isTrue();
    }

    @Test
    @DisplayName("未知材料与重复 id 只产生告警，不会让装载失败")
    void reportsWarningsInsteadOfThrowing(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("data.json"), """
                { "items": [
                    { "id": "a", "name": "甲" },
                    { "id": "a", "name": "甲-重复" }
                  ],
                  "recipes": [
                    { "id": "r1", "output": { "itemId": "a", "qty": 1 },
                      "ingredients": [{ "itemId": "ghost", "qty": 1 }] }
                  ] }
                """, StandardCharsets.UTF_8);

        GameData data = new DataLoader(props(dir.toString())).load();

        assertThat(data.warnings()).anyMatch(w -> w.contains("ghost"));
        assertThat(data.warnings()).anyMatch(w -> w.contains("重复"));
    }

    @Test
    @DisplayName("环路在装载时就会被发现")
    void detectsCycles(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("data.json"), """
                { "items": [{ "id": "a" }, { "id": "b" }],
                  "recipes": [
                    { "id": "ra", "output": { "itemId": "a", "qty": 1 }, "ingredients": [{ "itemId": "b", "qty": 1 }] },
                    { "id": "rb", "output": { "itemId": "b", "qty": 1 }, "ingredients": [{ "itemId": "a", "qty": 1 }] }
                  ] }
                """, StandardCharsets.UTF_8);

        GameData data = new DataLoader(props(dir.toString())).load();

        assertThat(data.warnings()).anyMatch(w -> w.contains("环路"));
    }

    @Test
    @DisplayName("目录为空时回落到 jar 内的 classpath 数据")
    void fallsBackToClasspath(@TempDir Path dir) {
        GameData data = new DataLoader(props(dir.toString())).load();

        assertThat(data.items()).isNotEmpty();
        assertThat(data.recipes()).isNotEmpty();
    }

    @Test
    @DisplayName("坏 JSON 会被明确报错，而不是静默半加载")
    void failsOnBrokenJson(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("broken.json"), "{ not json", StandardCharsets.UTF_8);

        DataLoader loader = new DataLoader(props(dir.toString()));
        assertThatThrownBy(loader::load).isInstanceOf(DataLoadingException.class);
    }
}
