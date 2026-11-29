CREATE TABLE reviews (
    review_id      UUID         NOT NULL,
    user_id        UUID         NOT NULL,
    user_full_name VARCHAR(255) NOT NULL,
    product_id     UUID         NOT NULL,
    rating         INTEGER      NOT NULL,
    comment        VARCHAR(1000),
    created_at     TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT reviews_pkey PRIMARY KEY (review_id),
    CONSTRAINT uk_reviews_user_product UNIQUE (user_id, product_id)
);