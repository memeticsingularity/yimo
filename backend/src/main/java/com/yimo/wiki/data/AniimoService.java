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
 * 「伊莫图鉴」生物资料数据。
 *
 * <p>由 {@code scripts/extract-aniimo.mjs} 从千岛「伊莫图鉴」小程序包导出到
 * {@code yimo.data-dir} 下的 {@code aniimo.json}。与 {@link EggMapService} 一样
 * 独立于配方图装载，按文件 mtime 缓存，重新导出后刷新页面即可生效。</p>
 */
@Service
public class AniimoService {

    private static final Logger log = LoggerFactory.getLogger(AniimoService.class);
    private static final String FILE_NAME = "aniimo.json";

    private final YimoProperties properties;
    private volatile Snapshot cache;

    public AniimoService(YimoProperties properties) {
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

    /** 按图鉴编号（如 001）查找单只伊莫的完整资料；找不到返回 null。 */
    public JsonNode findById(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        JsonNode creatures = current().path("creatures");
        for (JsonNode creature : creatures) {
            if (id.equals(creature.path("id").asText())) {
                return creature;
            }
        }
        return null;
    }

    private JsonNode loadFromClasspath() {
        ClassPathResource resource = new ClassPathResource("data/" + FILE_NAME);
        if (!resource.exists()) {
            throw new DataLoadingException(
                    "找不到 " + FILE_NAME + "，请先运行 node scripts/extract-aniimo.mjs");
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
