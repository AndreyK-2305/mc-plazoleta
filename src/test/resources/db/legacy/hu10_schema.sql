-- Hibernate DDL captured from the HU 10 Testcontainers suite on the MySQL 8.4 default collation.
CREATE TABLE categories (id bigint not null auto_increment, description varchar(1000) not null, name varchar(255) not null, primary key (id)) ENGINE=InnoDB;
CREATE TABLE dishes (active bit not null, price integer not null, category_id bigint not null, id bigint not null auto_increment, restaurant_id bigint not null, description varchar(1000) not null, image_url varchar(2048) not null, name varchar(255) not null, primary key (id)) ENGINE=InnoDB;
CREATE TABLE restaurant_employees (employee_id bigint not null, id bigint not null auto_increment, restaurant_id bigint not null, primary key (id)) ENGINE=InnoDB;
CREATE TABLE restaurants (id bigint not null auto_increment, owner_id bigint not null, phone_number varchar(13) not null, logo_url varchar(2048) not null, address varchar(255) not null, name varchar(255) not null, nit varchar(255) character set ascii collate ascii_bin not null, primary key (id)) ENGINE=InnoDB;
ALTER TABLE restaurant_employees ADD CONSTRAINT uk_restaurant_employees_employee UNIQUE (employee_id);
ALTER TABLE restaurants ADD CONSTRAINT uk_restaurants_nit UNIQUE (nit);
ALTER TABLE dishes ADD CONSTRAINT FKgbu6erefir17660qutbbjnma7 FOREIGN KEY (category_id) REFERENCES categories (id);
ALTER TABLE dishes ADD CONSTRAINT FKpslsa9mci7gsfhwukb3mx7s6n FOREIGN KEY (restaurant_id) REFERENCES restaurants (id);
ALTER TABLE restaurant_employees ADD CONSTRAINT fk_restaurant_employees_restaurant FOREIGN KEY (restaurant_id) REFERENCES restaurants (id);
