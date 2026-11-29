CREATE TABLE users (
    user_id UUID NOT NULL ,
    first_name VARCHAR(50) NOT NULL ,
    last_name VARCHAR(50) NOT NULL ,
    created_at TIMESTAMP(6) NOT NULL ,
    updated_at TIMESTAMP(6) NOT NULL ,
    CONSTRAINT users_pkey PRIMARY KEY (user_id)
);

CREATE TABLE addresses (
    address_id UUID NOT NULL ,
    user_id UUID NOT NULL ,
    title VARCHAR(100) NOT NULL ,
    country VARCHAR(50) NOT NULL ,
    city VARCHAR(100) NOT NULL ,
    street VARCHAR(200) NOT NULL ,
    zip_code VARCHAR(20),
    phone VARCHAR(20) NOT NULL ,
    is_default BOOLEAN NOT NULL ,
    CONSTRAINT addresses_pkey PRIMARY KEY (address_id),
    CONSTRAINT fk_addresses_user FOREIGN KEY (user_id) REFERENCES users (user_id)
);