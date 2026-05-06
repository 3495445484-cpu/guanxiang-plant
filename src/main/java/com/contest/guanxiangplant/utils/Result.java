package com.contest.guanxiangplant.utils;

import java.util.HashMap;
import java.util.Map;

public class Result extends HashMap<String, Object> {

    public static final int SUCCESS_CODE = 200;
    public static final int ERROR_CODE = 500;

    public Result() {
        super();
    }

    public Result(int code, String msg) {
        super.put("code", code);
        super.put("msg", msg);
    }

    public Result(int code, String msg, Object data) {
        super.put("code", code);
        super.put("msg", msg);
        if (data != null) {
            super.put("data", data);
        }
    }

    public static Result success() {
        return new Result(SUCCESS_CODE, "success");
    }

    public static Result success(Object data) {
        return new Result(SUCCESS_CODE, "success", data);
    }

    public static Result success(String msg, Object data) {
        return new Result(SUCCESS_CODE, msg, data);
    }

    public static Result error(String msg) {
        return new Result(ERROR_CODE, msg);
    }

    public static Result error(int code, String msg) {
        return new Result(code, msg);
    }

    public Result put(String key, Object value) {
        super.put(key, value);
        return this;
    }
}
