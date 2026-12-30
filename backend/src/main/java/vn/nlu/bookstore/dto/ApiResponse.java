package vn.nlu.bookstore.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Mọi phản hồi thành công đều có dạng { "data": ..., "meta": ... }. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(T data, Meta meta) {

    /** Thông tin phân trang (chỉ có khi trả danh sách). */
    public record Meta(int page, int size, long total) {}

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(data, null);
    }

    public static <T> ApiResponse<T> ok(T data, Meta meta) {
        return new ApiResponse<>(data, meta);
    }
}
