package com.yimo.wiki.api;

import com.yimo.wiki.api.dto.MetaDto;
import com.yimo.wiki.data.GameDataService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 数据集元信息模块。
 */
@RestController
@RequestMapping("/api")
public class MetaController {

    private final GameDataService dataService;

    public MetaController(GameDataService dataService) {
        this.dataService = dataService;
    }

    @GetMapping("/meta")
    public MetaDto meta() {
        return MetaView.toMeta(dataService.current());
    }
}
