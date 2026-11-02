package com.yimo.wiki.support;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * 数据文件的 JSON 读写器。
 *
 * <p>刻意不复用 Spring 容器的 ObjectMapper：数据加载属于「运维面」，
 * 需要宽松反序列化（忽略未知字段），这样以后往 JSON 里加字段不必改代码。</p>
 */
public final class Json {

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private Json() {
    }

    public static ObjectMapper mapper() {
        return MAPPER;
    }
}
