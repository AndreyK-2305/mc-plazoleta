ALTER TABLE order_notifications
DROP CHECK chk_order_notification_status,
    ADD CONSTRAINT chk_order_notification_status
        CHECK (
            status IN (
                'PENDING',
                'PROCESSING',
                'SENT',
                'FAILED',
                'CANCELLED'
            )
        );