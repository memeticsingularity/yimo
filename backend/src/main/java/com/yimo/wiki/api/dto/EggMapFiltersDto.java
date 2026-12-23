package com.yimo.wiki.api.dto;

/**
 * 抢蛋地图页的筛选条件，同时也是本地保存的设置资源。
 *
 * @param scope      all / current / historical
 * @param gate       main / sub
 * @param difficulty 难度 value，空串表示不限
 * @param direction  另一扇门相对方位 value，空串表示不限
 * @param dungeon    all / s1 / s2
 * @param boss       all / yes / no
 */
public record EggMapFiltersDto(
        String scope,
        String gate,
        String difficulty,
        String direction,
        String dungeon,
        String boss
) {
}
