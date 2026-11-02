package com.yimo.wiki.domain;

/**
 * 配方的一个输入材料。
 */
public record RecipeIngredient(String itemId, Integer qty) {

    public RecipeIngredient normalized() {
        return new RecipeIngredient(itemId, qty == null || qty <= 0 ? 1 : qty);
    }
}
