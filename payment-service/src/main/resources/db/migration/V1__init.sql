CREATE TABLE payments (
    payment_id UUID NOT NULL,
    order_id UUID NOT NULL,
    user_id UUID NOT NULL,
    amount NUMERIC(10,2) NOT NULL,
    payment_method VARCHAR(20) NOT NULL,
    payment_status VARCHAR(20) NOT NULL,
    gateway_transaction_id VARCHAR(255),
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT payments_pkey PRIMARY KEY (payment_id),
    CONSTRAINT uk_payments_order UNIQUE (order_id),
    CONSTRAINT payments_payment_method_check CHECK (payment_method IN ('STRIPE', 'PAYRIFF', 'PAYPAL', 'CASH_ON_DELIVERY')),
    CONSTRAINT payments_payment_status_check CHECK (payment_status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'REFUNDED', 'CANCELLED'))
);