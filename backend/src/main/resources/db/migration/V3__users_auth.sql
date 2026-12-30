-- V3: tài khoản, mã OTP, địa chỉ, yêu thích, giỏ hàng.

CREATE TABLE users (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    email           VARCHAR(255) NOT NULL,
    password_hash   VARCHAR(100) NOT NULL,              -- BCrypt, không bao giờ lưu mật khẩu gốc
    full_name       VARCHAR(100) NOT NULL,
    phone           VARCHAR(20)  NULL,
    role            VARCHAR(20)  NOT NULL DEFAULT 'USER',
    status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    email_verified  BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_role CHECK (role IN ('USER', 'ADMIN')),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'LOCKED'))
);

CREATE TABLE otp_codes (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    email       VARCHAR(255) NOT NULL,
    purpose     VARCHAR(20)  NOT NULL,                  -- REGISTER hoặc RESET_PASSWORD
    code_hash   VARCHAR(100) NOT NULL,                  -- lưu băm của mã 6 số
    expires_at  DATETIME     NOT NULL,
    attempts    INT          NOT NULL DEFAULT 0,        -- số lần nhập sai, quá 5 thì khóa mã
    consumed    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT ck_otp_purpose CHECK (purpose IN ('REGISTER', 'RESET_PASSWORD'))
);
CREATE INDEX idx_otp_email_purpose ON otp_codes (email, purpose);

CREATE TABLE addresses (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    user_id        BIGINT       NOT NULL,
    receiver_name  VARCHAR(100) NOT NULL,
    phone          VARCHAR(20)  NOT NULL,
    line1          VARCHAR(255) NOT NULL,               -- số nhà, đường
    ward           VARCHAR(100) NULL,
    district       VARCHAR(100) NULL,
    city           VARCHAR(100) NOT NULL,
    is_default     BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_addresses_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX idx_addresses_user ON addresses (user_id);

CREATE TABLE favorites (
    user_id     BIGINT   NOT NULL,
    book_id     BIGINT   NOT NULL,
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, book_id),
    CONSTRAINT fk_fav_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_fav_book FOREIGN KEY (book_id) REFERENCES books (id) ON DELETE CASCADE
);

CREATE TABLE cart_items (
    user_id     BIGINT   NOT NULL,
    book_id     BIGINT   NOT NULL,
    quantity    INT      NOT NULL,
    updated_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, book_id),
    CONSTRAINT fk_cart_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_cart_book FOREIGN KEY (book_id) REFERENCES books (id) ON DELETE CASCADE,
    CONSTRAINT ck_cart_qty CHECK (quantity BETWEEN 1 AND 99)
);
