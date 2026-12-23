package com.yimo.wiki.api.dto;

/**
 * 抢蛋地图页的筛选条件，同时也是本地保存的设置资源。
 *
 * @param scope      all / current / historical
 * @param gate       main / sub
 * @param difficulty 难度 value，空串表示不限
 * @param exitCat    出口方向类别："" / single / singleBlocked / double / quad
 * @param exitForm   出口形态：单通=方向，单禁=被挡方向，双通=ud/lr/ul/ur/dl/dr，其余为空串
 * @param dungeon    all / s1 / s2
 * @param boss       all / yes / no
 */
public record EggMapFiltersDto(
        String scope,
        String gate,
        String difficulty,
        String exitCat,
        String exitForm,
        String dungeon,
        String boss
) {
}
