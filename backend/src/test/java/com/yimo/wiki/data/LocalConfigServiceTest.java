package com.yimo.wiki.data;

import com.yimo.wiki.config.YimoProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class LocalConfigServiceTest {

    @Test
    @DisplayName("本地配置支持递归 patch，并落到被忽略的 local/settings.json")
    void patchesAndDeepMerges(@TempDir Path dir) throws Exception {
        Path localDir = dir.resolve("local");
        LocalConfigService service = new LocalConfigService(
                new YimoProperties(dir.resolve("data").toString(), true, List.of(), localDir.toString()));

        assertThat(service.current()).isEmpty();

        service.patch(Map.of("eggMapFilters", Map.of("dungeon", "s2", "difficulty", "chaos")));
        service.patch(Map.of("eggMapFilters", Map.of("boss", "yes")));

        Map<?, ?> filters = (Map<?, ?>) service.current().get("eggMapFilters");
        assertThat(filters.get("dungeon")).isEqualTo("s2");
        assertThat(filters.get("difficulty")).isEqualTo("chaos");
        assertThat(filters.get("boss")).isEqualTo("yes");

        String text = Files.readString(localDir.resolve("settings.json"));
        assertThat(text).contains("eggMapFilters").contains("chaos");
    }
}
