package com.yimo.wiki;

import com.yimo.wiki.data.GameDataService;
import com.yimo.wiki.domain.GameData;
import com.yimo.wiki.graph.CraftPlanner;
import com.yimo.wiki.graph.GraphService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 只验证 Spring 装配与真实数据的装载，HTTP 层由 scripts/smoke-test.ps1 覆盖。
 */
@SpringBootTest
class YimoWikiApplicationTests {

    @Autowired
    private GameDataService dataService;

    @Autowired
    private CraftPlanner planner;

    @Autowired
    private GraphService graphService;

    @Test
    @DisplayName("上下文启动后真实数据已就绪")
    void loadsRealData() {
        GameData data = dataService.current();

        assertThat(data.items()).hasSizeGreaterThan(5);
        assertThat(data.recipes()).hasSizeGreaterThan(3);
        assertThat(data.homeLevels()).hasSizeGreaterThan(3);
        assertThat(data.warnings()).isEmpty();
        assertThat(planner).isNotNull();
        assertThat(graphService).isNotNull();
    }
}
