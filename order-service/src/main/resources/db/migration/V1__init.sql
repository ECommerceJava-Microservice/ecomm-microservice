CREATE TABLE orders (
    order_id UUID NOT NULL,
    user_id UUID NOT NULL,
    order_status VARCHAR(20) NOT NULL,
    total_amount NUMERIC(10,2) NOT NULL,
    address_id UUID NOT NULL,
    address_title VARCHAR(100) NOT NULL,
    address_city VARCHAR(100) NOT NULL,
    address_street VARCHAR(200) NOT NULL,
    note VARCHAR(250),
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT orders_pkey PRIMARY KEY (order_id),
    CONSTRAINT orders_order_status_check CHECK (order_status IN ('PENDING', 'CONFIRMED', 'SHIPPED', 'DELIVERED', 'CANCELLED'))
);

CREATE INDEX idx_orders_user_id ON orders (user_id);

CREATE TABLE order_items (
    order_item_id UUID NOT NULL,
    order_id UUID NOT NULL,
    product_id UUID NOT NULL,
    product_name VARCHAR(100) NOT NULL,
    price NUMERIC(10,2) NOT NULL,
    quantity INTEGER NOT NULL,
    sub_total NUMERIC(10,2) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT order_items_pkey PRIMARY KEY (order_item_id),
    CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES orders (order_id)
);