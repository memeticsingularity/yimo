package com.yimo.wiki.api;

import com.yimo.wiki.data.LocalConfigService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 本地私有配置的读写接口。
 *
 * <p>GET 读取 settings.json；PATCH 递归合并（推荐，前端只提交自己负责的 key）；
 * PUT 整份替换。文件在 {@code yimo.local-config-dir}（默认 backend/local）下，已在 .gitignore 中。</p>
 */
@RestController
@RequestMapping("/api/v1/local-config")
public class LocalConfigController {

    private final LocalConfigService localConfigService;

    public LocalConfigController(LocalConfigService localConfigService) {
        this.localConfigService = localConfigService;
    }

    @GetMapping
    public Map<String, Object> get() {
        return localConfigService.current();
    }

    @PatchMapping
    public Map<String, Object> patch(@RequestBody Map<String, Object> patch) {
        return localConfigService.patch(patch);
    }

    @PutMapping
    public Map<String, Object> replace(@RequestBody Map<String, Object> config) {
        return localConfigService.replace(config);
    }
}
