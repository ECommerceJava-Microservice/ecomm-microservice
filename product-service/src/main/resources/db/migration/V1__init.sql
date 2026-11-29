CREATE TABLE categories (
    category_id UUID NOT NULL,
    category_name VARCHAR(25) NOT NULL,
    parent_id UUID,
    path VARCHAR(500) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6)NOT NULL ,
    CONSTRAINT categories_pkey PRIMARY KEY (category_id),
    CONSTRAINT uk_categories_name UNIQUE (category_name)
);

CREATE INDEX idx_category_path ON categories (path);

CREATE TABLE products (
    product_id UUID NOT NULL,
    category_id UUID NOT NULL,
    product_name VARCHAR(100) NOT NULL,
    description VARCHAR(500) NOT NULL,
    price NUMERIC(10,2) NOT NULL,
    discount NUMERIC(5,2),
    special_price NUMERIC(10,2),
    quantity INTEGER NOT NULL,
    image VARCHAR(255),
    image_id VARCHAR(255),
    created_by UUID NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT products_pkey PRIMARY KEY (product_id),
    CONSTRAINT fk_products_category FOREIGN KEY (category_id) REFERENCES categories (category_id)
);

CREATE TABLE processed_events (
    event_id UUID NOT NULL,
    processed_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT processed_events_pkey PRIMARY KEY (event_id)
);