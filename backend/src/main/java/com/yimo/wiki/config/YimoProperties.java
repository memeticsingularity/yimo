package com.yimo.wiki.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

/**
 * yimo.* 配置项。
 *
 * @param dataDir            数据目录，存在则优先读取（支持文件系统热重载）
 * @param allowReload        是否开放 /api/v1/admin/reload
 * @param corsAllowedOrigins 允许跨域的前端来源
 * @param localConfigDir     本地私有配置目录（默认在 git 忽略的 ./local 下）
 */
@ConfigurationProperties(prefix = "yimo")
public record YimoProperties(
        @DefaultValue("./data") String dataDir,
        @DefaultValue("false") boolean allowReload,
        @DefaultValue({"http://localhost:5201", "http://127.0.0.1:5201"}) List<String> corsAllowedOrigins,
        @DefaultValue("./local") String localConfigDir
) {
}
