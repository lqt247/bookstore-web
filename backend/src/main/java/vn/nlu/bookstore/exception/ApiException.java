package vn.nlu.bookstore.exception;

import org.springframework.http.HttpStatus;

/**
 * Ném lỗi nghiệp vụ ở service, ví dụ:
 *   throw new ApiException(HttpStatus.NOT_FOUND, "BOOK_NOT_FOUND", "Không tìm thấy sách");
 * GlobalExceptionHandler sẽ đổi thành JSON lỗi chuẩn cho frontend.
 */
public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }
}
