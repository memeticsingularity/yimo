package com.yimo.wiki.data;

import com.yimo.wiki.config.YimoProperties;
import com.yimo.wiki.support.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

/**
 * 「抢蛋大作战」地图数据。
 *
 * <p>数据由 {@code scripts/extract-egg-maps.mjs} 从千岛「伊莫图鉴」小程序包里导出，
 * 落在 {@code yimo.data-dir} 下的 {@code egg-maps.json}。它与配方数据分开装载：
 * 不进 {@link com.yimo.wiki.domain.GameData} 的配方图，按文件 mtime 缓存，
 * 改完文件刷新页面即可看到新数据（不用重启后端）。</p>
 */
@Service
public class EggMapService {

    private static final Logger log = LoggerFactory.getLogger(EggMapService.class);
    private static final String FILE_NAME = "egg-maps.json";

    private final YimoProperties properties;
    private volatile Snapshot cache;

    public EggMapService(YimoProperties properties) {
        this.properties = properties;
    }

    public JsonNode current() {
        Path file = Path.of(properties.dataDir()).toAbsolutePath().normalize().resolve(FILE_NAME);
        try {
            if (Files.isRegularFile(file)) {
                FileTime modified = Files.getLastModifiedTime(file);
                Snapshot snapshot = cache;
                if (snapshot != null && modified.equals(snapshot.modified())) {
                    return snapshot.content();
                }
                JsonNode root = parse(Files.readString(file, StandardCharsets.UTF_8));
                cache = new Snapshot(modified, root);
                log.info("装载 {}（{}）", FILE_NAME, file);
                return root;
            }
            return loadFromClasspath();
        } catch (IOException e) {
            throw new DataLoadingException("读取 " + FILE_NAME + " 失败：" + e.getMessage(), e);
        }
    }

    private JsonNode loadFromClasspath() {
        ClassPathResource resource = new ClassPathResource("data/" + FILE_NAME);
        if (!resource.exists()) {
            throw new DataLoadingException(
                    "找不到 " + FILE_NAME + "，请先运行 node scripts/extract-egg-maps.mjs");
        }
        try (InputStream in = resource.getInputStream()) {
            return parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new DataLoadingException("读取 classpath:/data/" + FILE_NAME + " 失败", e);
        }
    }

    private JsonNode parse(String text) {
        try {
            return Json.mapper().readTree(text);
        } catch (RuntimeException e) {
            throw new DataLoadingException(FILE_NAME + " JSON 解析失败：" + e.getMessage(), e);
        }
    }

    private record Snapshot(FileTime modified, JsonNode content) {
    }
}
