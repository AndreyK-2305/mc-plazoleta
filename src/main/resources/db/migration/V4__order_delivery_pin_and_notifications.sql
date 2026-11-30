ALTER TABLE orders
    ADD COLUMN delivery_pin_hash CHAR(64)
        CHARACTER SET ascii
        COLLATE ascii_bin
    NULL;

CREATE TABLE order_notifications (

                                     notification_id CHAR(36)
                                                         CHARACTER SET ascii
                                         COLLATE ascii_bin
                                                     NOT NULL,

                                     order_id BIGINT NOT NULL,

                                     encrypted_pin VARBINARY(128) NULL,

                                     status VARCHAR(16)
                                                         CHARACTER SET ascii
                                         COLLATE ascii_bin
                                                     NOT NULL,

                                     attempts INT NOT NULL DEFAULT 0,

                                     created_at DATETIME(6) NOT NULL,

                                     next_attempt_at DATETIME(6) NULL,

                                     lease_token CHAR(36)
                                                         CHARACTER SET ascii
                                         COLLATE ascii_bin
                                         NULL,

                                     lease_until DATETIME(6) NULL,

                                     sent_at DATETIME(6) NULL,

                                     provider_message_id VARCHAR(64) NULL,

                                     PRIMARY KEY (notification_id),

                                     CONSTRAINT uk_order_notification_order
                                         UNIQUE (order_id),

                                     CONSTRAINT fk_order_notification_order
                                         FOREIGN KEY (order_id)
                                             REFERENCES orders (id),

                                     CONSTRAINT chk_order_notification_status
                                         CHECK (
                                             status IN (
                                                        'PENDING',
                                                        'PROCESSING',
                                                        'SENT',
                                                        'FAILED'
                                                 )
                                             ),

                                     CONSTRAINT chk_order_notification_attempts
                                         CHECK (attempts >= 0),

                                     INDEX idx_order_notification_pending (
        status,
        next_attempt_at
    ),

                                     INDEX idx_order_notification_lease (
        status,
        lease_until
    )

) ENGINE=InnoDB
    DEFAULT CHARSET=utf8mb4
    COLLATE=utf8mb4_0900_ai_ci;