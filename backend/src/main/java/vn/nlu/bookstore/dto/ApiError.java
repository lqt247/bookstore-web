package vn.nlu.bookstore.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Map;

/** Mọi lỗi đều có dạng { "error": { "code", "message", "fields" } }. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(Body error) {

    public record Body(String code, String message, Map<String, String> fields) {}

    public static ApiError of(String code, String message) {
        return new ApiError(new Body(code, message, null));
    }

    public static ApiError of(String code, String message, Map<String, String> fields) {
        return new ApiError(new Body(code, message, fields));
    }
}
