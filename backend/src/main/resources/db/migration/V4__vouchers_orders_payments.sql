-- V4: voucher, đơn hàng, chi tiết đơn, lịch sử trạng thái, thanh toán.

CREATE TABLE vouchers (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    code            VARCHAR(30)  NOT NULL,
    description     VARCHAR(255) NULL,
    discount_type   VARCHAR(10)  NOT NULL,              -- PERCENT (giảm %) hoặc FIXED (giảm số tiền)
    discount_value  INT          NOT NULL,
    min_order       INT          NOT NULL DEFAULT 0,    -- đơn tối thiểu để áp dụng
    max_discount    INT          NULL,                  -- trần giảm khi dùng PERCENT
    usage_limit     INT          NULL,                  -- NULL = không giới hạn lượt
    used_count      INT          NOT NULL DEFAULT 0,
    starts_at       DATETIME     NULL,
    expires_at      DATETIME     NULL,
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uq_vouchers_code UNIQUE (code),
    CONSTRAINT ck_vouchers_type CHECK (discount_type IN ('PERCENT', 'FIXED')),
    CONSTRAINT ck_vouchers_value CHECK (discount_value > 0)
);

CREATE TABLE orders (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    code            VARCHAR(20)  NOT NULL,              -- mã hiển thị cho khách, ví dụ DH-1043
    user_id         BIGINT       NOT NULL,
    status          VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    payment_method  VARCHAR(10)  NOT NULL,              -- COD hoặc VNPAY
    payment_status  VARCHAR(10)  NOT NULL DEFAULT 'UNPAID',
    subtotal        INT          NOT NULL,              -- tổng tiền hàng
    shipping_fee    INT          NOT NULL,
    discount        INT          NOT NULL DEFAULT 0,
    total           INT          NOT NULL,              -- subtotal + shipping_fee - discount
    voucher_code    VARCHAR(30)  NULL,                  -- lưu mã đã dùng (không khóa ngoại để voucher bị xóa vẫn giữ lịch sử)
    receiver_name   VARCHAR(100) NOT NULL,              -- chụp lại địa chỉ tại thời điểm đặt
    phone           VARCHAR(20)  NOT NULL,
    address         VARCHAR(500) NOT NULL,
    note            VARCHAR(500) NULL,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uq_orders_code UNIQUE (code),
    CONSTRAINT fk_orders_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_orders_status CHECK (status IN ('PENDING', 'CONFIRMED', 'SHIPPING', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_orders_pay_method CHECK (payment_method IN ('COD', 'VNPAY')),
    CONSTRAINT ck_orders_pay_status CHECK (payment_status IN ('UNPAID', 'PAID', 'FAILED', 'REFUNDED')),
    CONSTRAINT ck_orders_total CHECK (total >= 0)
);
CREATE INDEX idx_orders_user ON orders (user_id, created_at);
CREATE INDEX idx_orders_status ON orders (status);

CREATE TABLE order_items (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    order_id    BIGINT       NOT NULL,
    book_id     BIGINT       NOT NULL,
    title       VARCHAR(255) NOT NULL,                  -- chụp lại tên và giá tại lúc mua
    unit_price  INT          NOT NULL,
    quantity    INT          NOT NULL,
    line_total  INT          NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_items_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE,
    CONSTRAINT fk_items_book FOREIGN KEY (book_id) REFERENCES books (id),
    CONSTRAINT ck_items_qty CHECK (quantity > 0)
);
CREATE INDEX idx_items_order ON order_items (order_id);
CREATE INDEX idx_items_book ON order_items (book_id);

CREATE TABLE order_status_history (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    order_id    BIGINT       NOT NULL,
    status      VARCHAR(20)  NOT NULL,
    note        VARCHAR(255) NULL,
    changed_by  BIGINT       NULL,                      -- user_id của người đổi (NULL = hệ thống)
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_hist_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE
);
CREATE INDEX idx_hist_order ON order_status_history (order_id);

CREATE TABLE payments (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    order_id         BIGINT       NOT NULL,
    provider         VARCHAR(10)  NOT NULL,             -- COD hoặc VNPAY
    txn_ref          VARCHAR(50)  NOT NULL,             -- mã giao dịch phía shop gửi VNPay
    amount           INT          NOT NULL,
    status           VARCHAR(10)  NOT NULL DEFAULT 'PENDING',
    provider_txn_no  VARCHAR(50)  NULL,                 -- mã giao dịch phía VNPay trả về
    raw_response     TEXT         NULL,                 -- lưu nguyên dữ liệu IPN để đối soát
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    paid_at          DATETIME     NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_payments_txn_ref UNIQUE (txn_ref),
    CONSTRAINT fk_payments_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT ck_payments_status CHECK (status IN ('PENDING', 'SUCCESS', 'FAILED'))
);
CREATE INDEX idx_payments_order ON payments (order_id);
