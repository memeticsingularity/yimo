package com.yimo.wiki.api;

import com.yimo.wiki.api.dto.MetaDto;
import com.yimo.wiki.config.YimoProperties;
import com.yimo.wiki.data.GameDataService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 运维管理接口（仅本地开发环境开放）。
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final GameDataService dataService;
    private final YimoProperties properties;

    public AdminController(GameDataService dataService, YimoProperties properties) {
        this.dataService = dataService;
        this.properties = properties;
    }

    /**
     * 改完 backend/data 下的 JSON 后调一下，无需重启后端。
     */
    @PostMapping("/reload")
    public MetaDto reload() {
        if (!properties.allowReload()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "yimo.allow-reload=false，已禁用热重载");
        }
        return MetaView.toMeta(dataService.reload());
    }
}
