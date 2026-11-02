package com.yimo.wiki.data;

/**
 * 数据装载失败（目录为空、JSON 语法错误等）。
 */
public class DataLoadingException extends RuntimeException {

    public DataLoadingException(String message) {
        super(message);
    }

    public DataLoadingException(String message, Throwable cause) {
        super(message, cause);
    }
}
