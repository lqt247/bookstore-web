-- V5: đánh giá (có cột cho AI phân loại cảm xúc), sự kiện hành vi và độ tương đồng sách cho gợi ý.

CREATE TABLE reviews (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    user_id          BIGINT       NOT NULL,
    book_id          BIGINT       NOT NULL,
    rating           INT          NOT NULL,
    content          VARCHAR(2000) NULL,
    sentiment        VARCHAR(10)  NULL,                 -- POSITIVE / NEUTRAL / NEGATIVE, do dịch vụ AI điền
    sentiment_score  DECIMAL(4,3) NULL,
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uq_reviews_user_book UNIQUE (user_id, book_id),   -- mỗi người đánh giá một sách một lần
    CONSTRAINT fk_reviews_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_reviews_book FOREIGN KEY (book_id) REFERENCES books (id) ON DELETE CASCADE,
    CONSTRAINT ck_reviews_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT ck_reviews_sentiment CHECK (sentiment IS NULL OR sentiment IN ('POSITIVE', 'NEUTRAL', 'NEGATIVE'))
);
CREATE INDEX idx_reviews_book ON reviews (book_id, created_at);

CREATE TABLE user_events (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    user_id     BIGINT      NULL,                       -- NULL = khách chưa đăng nhập
    book_id     BIGINT      NOT NULL,
    event_type  VARCHAR(20) NOT NULL,                   -- VIEW, ADD_TO_CART, FAVORITE, PURCHASE
    created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_events_book FOREIGN KEY (book_id) REFERENCES books (id) ON DELETE CASCADE,
    CONSTRAINT ck_events_type CHECK (event_type IN ('VIEW', 'ADD_TO_CART', 'FAVORITE', 'PURCHASE'))
);
CREATE INDEX idx_events_user ON user_events (user_id, created_at);
CREATE INDEX idx_events_book ON user_events (book_id);

CREATE TABLE book_similarities (
    book_id          BIGINT       NOT NULL,
    similar_book_id  BIGINT       NOT NULL,
    score            DECIMAL(5,4) NOT NULL,             -- do dịch vụ AI tính và ghi vào
    PRIMARY KEY (book_id, similar_book_id),
    CONSTRAINT fk_sim_book FOREIGN KEY (book_id) REFERENCES books (id) ON DELETE CASCADE,
    CONSTRAINT fk_sim_other FOREIGN KEY (similar_book_id) REFERENCES books (id) ON DELETE CASCADE
);
