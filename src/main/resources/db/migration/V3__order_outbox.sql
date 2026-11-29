CREATE TABLE order_outbox (
    event_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    order_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    restaurant_id BIGINT NOT NULL,
    employee_id BIGINT NULL,
    previous_status VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NULL,
    new_status VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    occurred_at DATETIME(6) NOT NULL,
    published_at DATETIME(6) NULL,
    PRIMARY KEY (event_id),
    CONSTRAINT fk_order_outbox_order FOREIGN KEY (order_id) REFERENCES orders (id),
    INDEX idx_order_outbox_pending (published_at, occurred_at, event_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
