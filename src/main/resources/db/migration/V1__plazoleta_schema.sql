CREATE TABLE categories (
    id BIGINT NOT NULL AUTO_INCREMENT,
    description VARCHAR(1000) NOT NULL,
    name VARCHAR(255) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE restaurants (
    id BIGINT NOT NULL AUTO_INCREMENT,
    owner_id BIGINT NOT NULL,
    phone_number VARCHAR(13) NOT NULL,
    logo_url VARCHAR(2048) NOT NULL,
    address VARCHAR(255) NOT NULL,
    name VARCHAR(255) NOT NULL,
    nit VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_restaurants_nit UNIQUE (nit)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE dishes (
    active BIT NOT NULL,
    price INT NOT NULL,
    category_id BIGINT NOT NULL,
    id BIGINT NOT NULL AUTO_INCREMENT,
    restaurant_id BIGINT NOT NULL,
    description VARCHAR(1000) NOT NULL,
    image_url VARCHAR(2048) NOT NULL,
    name VARCHAR(255) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT FKgbu6erefir17660qutbbjnma7 FOREIGN KEY (category_id) REFERENCES categories (id),
    CONSTRAINT FKpslsa9mci7gsfhwukb3mx7s6n FOREIGN KEY (restaurant_id) REFERENCES restaurants (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE restaurant_employees (
    employee_id BIGINT NOT NULL,
    id BIGINT NOT NULL AUTO_INCREMENT,
    restaurant_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_restaurant_employees_employee UNIQUE (employee_id),
    CONSTRAINT fk_restaurant_employees_restaurant FOREIGN KEY (restaurant_id) REFERENCES restaurants (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
