package com.yimo.wiki.graph;

import com.yimo.wiki.api.dto.GraphDto;
import com.yimo.wiki.domain.DataFileFixture;
import com.yimo.wiki.domain.GameData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GraphServiceTest {

    private final GraphService graphService = new GraphService();
    private final GameData data = DataFileFixture.desktopSet();

    @Test
    @DisplayName("向下切片只保留可达节点，无关物品不会出现在响应里")
    void slicesDownstreamOnly() {
        GraphDto slice = graphService.slice(data, "desk", 3, GraphService.Direction.DOWN, null);

        assertThat(slice.nodes()).extracting(GraphDto.GraphNodeDto::id)
                .containsExactlyInAnyOrder("desk", "plank", "bench", "log");
        assertThat(slice.nodes()).extracting(GraphDto.GraphNodeDto::id).doesNotContain("incense", "honey");
        assertThat(slice.edges()).anyMatch(e -> e.from().equals("desk") && e.to().equals("plank"));
    }

    @Test
    @DisplayName("向上切片拿到「能用来做什么」")
    void slicesUpstream() {
        GraphDto slice = graphService.slice(data, "log", 3, GraphService.Direction.UP, null);

        assertThat(slice.nodes()).extracting(GraphDto.GraphNodeDto::id)
                .containsExactlyInAnyOrder("log", "plank", "bench", "desk");
    }

    @Test
    @DisplayName("深度限制生效")
    void respectsDepth() {
        GraphDto slice = graphService.slice(data, "desk", 1, GraphService.Direction.DOWN, null);

        assertThat(slice.nodes()).extracting(GraphDto.GraphNodeDto::id)
                .containsExactlyInAnyOrder("desk", "plank", "bench");
    }

    @Test
    @DisplayName("不指定 rootId 时返回全量图")
    void returnsWholeGraph() {
        GraphDto slice = graphService.slice(data, null, null, null, null);

        assertThat(slice.nodes()).hasSize(data.items().size());
        assertThat(slice.truncated()).isFalse();
    }

    @Test
    @DisplayName("非法方向与未知物品都按参数错误处理")
    void rejectsBadInput() {
        assertThatThrownBy(() -> GraphService.Direction.parse("sideways"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> graphService.slice(data, "nope", 1, GraphService.Direction.DOWN, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("节点上限会截断并标记 truncated")
    void honorsNodeLimit() {
        GraphDto slice = graphService.slice(data, null, null, GraphService.Direction.DOWN, 2);

        assertThat(slice.nodes().size()).isLessThanOrEqualTo(2);
        assertThat(slice.truncated()).isTrue();
        assertThat(List.copyOf(slice.nodes())).isNotEmpty();
    }
}
