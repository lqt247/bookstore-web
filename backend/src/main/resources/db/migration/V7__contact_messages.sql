-- Tin nhắn liên hệ/hỗ trợ từ khách (gửi được cả khi chưa đăng nhập)
CREATE TABLE contact_messages (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    user_id     BIGINT        NULL,
    name        VARCHAR(100)  NOT NULL,
    email       VARCHAR(255)  NOT NULL,
    subject     VARCHAR(150)  NOT NULL,
    message     VARCHAR(4000) NOT NULL,
    status      VARCHAR(10)   NOT NULL DEFAULT 'NEW',   -- NEW / DONE
    created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT ck_contact_status CHECK (status IN ('NEW', 'DONE'))
);
CREATE INDEX idx_contact_status ON contact_messages (status, created_at);
