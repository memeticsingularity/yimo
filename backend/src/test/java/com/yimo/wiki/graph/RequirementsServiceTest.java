package com.yimo.wiki.graph;

import com.yimo.wiki.api.dto.ItemRequirementsDto;
import com.yimo.wiki.data.GameDataService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RequirementsServiceTest {

    /** 直接用演示数据做集成式验证。 */
    private final GameDataService dataService = new GameDataService(
            new com.yimo.wiki.data.DataLoader(
                    new com.yimo.wiki.config.YimoProperties(
                            "J:/memeticsingularity/IdeaProjects/yimo/backend/data", true, List.of(), "./local")));
    private final RequirementsService service = new RequirementsService(
            dataService, new CraftPlanner(), new com.yimo.wiki.api.ItemQueryService(dataService));

    @Test
    @DisplayName("焦糖坚果片：追溯到抓夹烹饪炉 5 级 → 房车 20 级，含工作量与能量")
    void tracesCaramelNutSlice() {
        dataService.afterPropertiesSet();
        ItemRequirementsDto dto = service.trace("caramel-nut-slice");

        assertThat(dto.station().id()).isEqualTo("claw-cooking-stove");
        assertThat(dto.station().level()).isEqualTo(5);
        assertThat(dto.requiredHomeLevel()).isEqualTo(20);
        assertThat(dto.maxRequiredHomeLevel()).isEqualTo(20);
        assertThat(dto.workloadSeconds()).isEqualTo(243);
        assertThat(dto.energy()).isEqualTo(45570);
        // 材料枫糖汁来自林地 3 级（房车 15 级）
        assertThat(dto.levelNeeds()).anyMatch(n ->
                n.stationId().equals("woodland") && n.stationLevel() == 3 && n.requiredHomeLevel() == 15);
        assertThat(dto.recipe().ingredients()).extracting("itemId")
                .containsExactlyInAnyOrder("nuts", "maple-syrup");
    }

    @Test
    @DisplayName("椰子：配方由生态模块 Lv.8 解锁，需房车 18 级")
    void tracesComponentUnlock() {
        dataService.afterPropertiesSet();
        ItemRequirementsDto dto = service.trace("coconut");

        assertThat(dto.unlockedByComponent()).isNotNull();
        assertThat(dto.unlockedByComponent().id()).isEqualTo("eco-module");
        assertThat(dto.unlockedByComponent().level()).isEqualTo(8);
        assertThat(dto.unlockedByComponent().requiredHomeLevel()).isEqualTo(18);
        // 整体最高房车等级 = max(组件 18, 林地 3 级 15) = 18
        assertThat(dto.maxRequiredHomeLevel()).isEqualTo(18);
    }

    @Test
    @DisplayName("枫糖汁：林地 3 级产出，推荐冰冻环境，需房车 15 级")
    void tracesMapleSyrup() {
        dataService.afterPropertiesSet();
        ItemRequirementsDto dto = service.trace("maple-syrup");

        assertThat(dto.station().id()).isEqualTo("woodland");
        assertThat(dto.station().level()).isEqualTo(3);
        assertThat(dto.requiredHomeLevel()).isEqualTo(15);
        assertThat(dto.environment()).isEqualTo("冰冻");
        assertThat(dto.workloadSeconds()).isEqualTo(2400);
    }
}
