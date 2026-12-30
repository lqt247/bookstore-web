-- Thông tin xuất bản của sách (nhập được từ file CSV hoặc nguồn Google Books)
ALTER TABLE books ADD COLUMN publisher    VARCHAR(150) NULL;
ALTER TABLE books ADD COLUMN publish_year INT          NULL;
ALTER TABLE books ADD COLUMN pages        INT          NULL;

-- Lịch sử mỗi lần admin nhập sách từ file
CREATE TABLE book_imports (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    admin_id       BIGINT       NOT NULL,
    file_name      VARCHAR(255) NOT NULL,
    total_rows     INT          NOT NULL,
    created_count  INT          NOT NULL,
    skipped_count  INT          NOT NULL,
    error_count    INT          NOT NULL,
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_book_imports_admin FOREIGN KEY (admin_id) REFERENCES users (id)
);
