package com.yimo.wiki.api;

import com.yimo.wiki.api.dto.GraphDto;
import com.yimo.wiki.data.GameDataService;
import com.yimo.wiki.graph.GraphService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 关系图切片：只返回与目标连通的节点和边。
 */
@RestController
@RequestMapping("/api/v1/graph")
public class GraphController {

    private final GraphService graphService;
    private final GameDataService dataService;

    public GraphController(GraphService graphService, GameDataService dataService) {
        this.graphService = graphService;
        this.dataService = dataService;
    }

    @GetMapping
    public GraphDto slice(@RequestParam(required = false) String rootId,
                          @RequestParam(required = false) Integer depth,
                          @RequestParam(required = false) String direction,
                          @RequestParam(required = false) Integer limit) {
        return graphService.slice(dataService.current(), rootId, depth,
                GraphService.Direction.parse(direction), limit);
    }
}
