package com.yimo.wiki.graph;

import com.yimo.wiki.api.dto.CraftPlanRequest;
import com.yimo.wiki.api.dto.CraftStepDto;
import com.yimo.wiki.api.dto.MaterialLineDto;
import com.yimo.wiki.api.dto.PlanResultDto;
import com.yimo.wiki.api.dto.TreeNodeDto;
import com.yimo.wiki.domain.DataFileFixture;
import com.yimo.wiki.domain.GameData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CraftPlannerTest {

    private final CraftPlanner planner = new CraftPlanner();
    private final GameData data = DataFileFixture.desktopSet();

    @Test
    @DisplayName("逐层展开：多层产物最终只落到基础材料")
    void expandsToRawMaterials() {
        PlanResultDto plan = planner.plan(data, new CraftPlanRequest("desk", 1, Map.of(), null, null, false));

        assertThat(plan.tree().itemId()).isEqualTo("desk");
        assertThat(plan.tree().children()).hasSize(2);

        List<MaterialLineDto> raws = plan.rawMaterials();
        assertThat(raws).extracting(MaterialLineDto::itemId).containsExactly("log");
        // desk 需要 2 木板 + 建造台 1 个（建造台本身又要 1 木板），每块木板 2 原木
        assertThat(raws.get(0).qty()).isEqualTo(6);
        assertThat(plan.warnings()).isEmpty();
    }

    @Test
    @DisplayName("产出取整：需要 3 个、每次产 2 个 -> 做 2 次并把溢出记在 surplus")
    void roundsCraftRunsUp() {
        GameData powder = DataFileFixture.powderSet();
        PlanResultDto plan = planner.plan(powder, new CraftPlanRequest("powder", 3, Map.of(), null, null, false));

        TreeNodeDto node = plan.tree();
        assertThat(node.craftRuns()).isEqualTo(2);
        assertThat(node.producedQty()).isEqualTo(4);
        assertThat(node.surplus()).isEqualTo(1);
        assertThat(plan.rawMaterials().get(0).qty()).isEqualTo(6);
    }

    @Test
    @DisplayName("库存抵扣：已有的材料不再展开，也不会出现在材料清单里")
    void deductsOwnedItems() {
        PlanResultDto plan = planner.plan(data,
                new CraftPlanRequest("desk", 1, Map.of("log", 4), null, null, false));

        assertThat(plan.tree().children().get(0).children().get(0).ownedUsed()).isEqualTo(4);
        assertThat(plan.rawMaterials()).extracting(MaterialLineDto::qty).containsExactly(2);
    }

    @Test
    @DisplayName("替代配方：优先级最高的那条被默认选中，也可以显式指定")
    void picksRecipeByPriorityAndOverride() {
        PlanResultDto defaultPlan = planner.plan(data,
                new CraftPlanRequest("incense", 1, Map.of(), null, null, false));
        assertThat(defaultPlan.tree().recipeId()).isEqualTo("recipe:incense-fast");

        PlanResultDto pinned = planner.plan(data,
                new CraftPlanRequest("incense", 1, Map.of(), null, Map.of("incense", "recipe:incense-slow"), false));
        assertThat(pinned.tree().recipeId()).isEqualTo("recipe:incense-slow");
    }

    @Test
    @DisplayName("合成步骤按先底层后上层排序")
    void ordersStepsBottomUp() {
        PlanResultDto plan = planner.plan(data, new CraftPlanRequest("desk", 1, Map.of(), null, null, false));

        List<String> order = plan.steps().stream().map(CraftStepDto::outputItemId).toList();
        // 木板 -> 建造台 -> 桌子，严格自底向上
        assertThat(order).containsExactly("plank", "bench", "desk");
    }

    @Test
    @DisplayName("环路不会导致死循环，而是被截断并给出告警")
    void survivesCycles() {
        GameData cyclic = DataFileFixture.cyclicSet();
        PlanResultDto plan = planner.plan(cyclic, new CraftPlanRequest("a", 1, Map.of(), null, null, false));

        // a -> b -> a：第三次进入 a 时命中环路保护
        assertThat(plan.tree().children().get(0).children().get(0).cycle()).isTrue();
        assertThat(plan.warnings()).anyMatch(w -> w.contains("环路"));
    }

    @Test
    @DisplayName("深度上限会截断展开")
    void respectsMaxDepth() {
        PlanResultDto plan = planner.plan(data, new CraftPlanRequest("desk", 1, Map.of(), 1, null, false));

        assertThat(plan.tree().children().get(0).truncated()).isTrue();
        assertThat(plan.warnings()).anyMatch(w -> w.contains("深度"));
    }

    @Test
    @DisplayName("工作站成本单独展开，且不会反向污染主材料清单")
    void computesStationRequirements() {
        PlanResultDto plan = planner.plan(data, new CraftPlanRequest("desk", 1, Map.of(), null, null, true));

        assertThat(plan.stations()).extracting(PlanResultDto.StationUsageDto::id).containsExactly("bench");
        // 建造台是可合成物品，因此会单独列出它的树
        assertThat(plan.stationRequirements()).hasSize(1);
        assertThat(plan.stationRequirements().get(0).itemId()).isEqualTo("bench");
    }
}
