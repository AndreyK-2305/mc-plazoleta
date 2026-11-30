ALTER TABLE orders
    ADD COLUMN delivery_pin_failed_attempts INT NOT NULL DEFAULT 0,
    ADD COLUMN delivery_pin_locked_until DATETIME(6) NULL,
    ADD CONSTRAINT chk_delivery_pin_failed_attempts
        CHECK (delivery_pin_failed_attempts >= 0);