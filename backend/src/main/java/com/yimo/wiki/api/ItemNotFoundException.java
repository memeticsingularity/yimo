package com.yimo.wiki.api;

/**
 * 查不到物品 / 配方时抛这个，统一映射成 404。
 */
public class ItemNotFoundException extends RuntimeException {

    public ItemNotFoundException(String message) {
        super(message);
    }
}
