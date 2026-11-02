package com.yimo.wiki.domain;

import java.util.List;

/**
 * 一个「东西」：产物、材料、种子、工作站条目都算 item。
 *
 * @param id          稳定标识，前端与配方都引用它，改动会导致现有配方失联
 * @param name        中文名
 * @param englishName 英文名，便于对照 wiki
 * @param category    分类，例如 material / ingredient / food / component / station
 * @param tier        层级，数字越大越后期，用于排序与视觉分级
 * @param icon        图标（emoji 或前端约定的图标 key）
 * @param source      获取方式：craft / gather / plant / shop / quest
 * @param tags        自由标签，例如 家园、调香、限时
 * @param description 说明
 * @param environment 推荐环境（如 冰冻），原材料生产设施产出时 relevant
 * @param workload    工作量（秒），加工一次所需时间
 * @param energy      提供的能量值
 */
public record Item(
        String id,
        String name,
        String englishName,
        String category,
        Integer tier,
        String icon,
        String source,
        List<String> tags,
        String description,
        String environment,
        Integer workload,
        Integer energy
) {

    /** 补齐默认值，保证下游不必到处判空。 */
    public Item normalized() {
        return new Item(
                id,
                name == null ? id : name,
                englishName,
                category == null ? "misc" : category,
                tier == null ? 1 : tier,
                icon == null ? "❔" : icon,
                source == null ? "craft" : source,
                tags == null ? List.of() : List.copyOf(tags),
                description,
                environment,
                workload,
                energy
        );
    }
}
