-- V1: bảng danh mục và sách.
-- Quy tắc: KHÔNG sửa file này sau khi đã chạy. Muốn đổi bảng thì tạo V2__...sql mới.

CREATE TABLE categories (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    name        VARCHAR(100) NOT NULL,
    slug        VARCHAR(120) NOT NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uq_categories_name UNIQUE (name),
    CONSTRAINT uq_categories_slug UNIQUE (slug)
);

CREATE TABLE books (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    title         VARCHAR(255)  NOT NULL,
    author        VARCHAR(255)  NOT NULL,
    category_id   BIGINT        NOT NULL,
    isbn          VARCHAR(20)   NULL,
    description   TEXT          NULL,
    price         INT           NOT NULL,            -- giá bán, đơn vị đồng (79000)
    old_price     INT           NULL,                -- giá gốc để hiện giá gạch ngang
    stock         INT           NOT NULL DEFAULT 0,  -- tồn kho
    cover_url     VARCHAR(500)  NULL,                -- đường dẫn ảnh bìa (Cloudflare R2)
    rating_avg    DECIMAL(2,1)  NOT NULL DEFAULT 0,
    rating_count  INT           NOT NULL DEFAULT 0,
    created_at    TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_books_category FOREIGN KEY (category_id) REFERENCES categories (id),
    CONSTRAINT uq_books_isbn UNIQUE (isbn),
    CONSTRAINT ck_books_price CHECK (price >= 0),
    CONSTRAINT ck_books_stock CHECK (stock >= 0)
);

CREATE INDEX idx_books_category ON books (category_id);
CREATE INDEX idx_books_title ON books (title);
