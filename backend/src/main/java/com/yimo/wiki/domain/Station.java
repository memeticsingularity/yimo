package com.yimo.wiki.domain;

/**
 * 工作站（调香台、建造台……）。配方里的 station 字段引用它的 id。
 */
public record Station(String id, String name, String icon, String description, String unlock) {

    public Station normalized() {
        return new Station(
                id,
                name == null || name.isBlank() ? id : name,
                icon == null ? "🛠" : icon,
                description,
                unlock
        );
    }
}
