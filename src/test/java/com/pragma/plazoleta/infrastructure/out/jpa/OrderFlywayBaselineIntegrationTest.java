package com.pragma.plazoleta.infrastructure.out.jpa;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Testcontainers
class OrderFlywayBaselineIntegrationTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @Test
    void shouldRequireExplicitBaselineAndKeepTheHu10SchemaAndData() {
        var dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        new ResourceDatabasePopulator(new ClassPathResource("db/legacy/hu10_schema.sql")).execute(dataSource);
        var jdbc = new JdbcTemplate(dataSource);
        insertLegacyFixtures(jdbc);

        var tables = List.of("restaurants", "categories", "dishes", "restaurant_employees");
        List<String> schemasBefore = tables.stream().map(table -> showCreate(jdbc, table)).toList();
        List<List<Map<String, Object>>> dataBefore = tables.stream()
                .map(table -> jdbc.queryForList("SELECT * FROM " + table)).toList();

        Flyway flyway = Flyway.configure().dataSource(dataSource).baselineVersion("1").load();
        assertThrows(FlywayException.class, flyway::migrate);
        flyway.baseline();
        assertEquals(6, flyway.migrate().migrationsExecuted);
        flyway.validate();

        assertEquals(List.of("1:BASELINE", "2:SQL", "3:SQL", "4:SQL", "5:SQL", "6:SQL", "7:SQL"), jdbc.queryForList("""
                SELECT CONCAT(version, ':', type) FROM flyway_schema_history WHERE success ORDER BY installed_rank
                """, String.class));
        assertEquals(schemasBefore, tables.stream().map(table -> showCreate(jdbc, table)).toList());
        assertEquals(dataBefore, tables.stream().map(table -> jdbc.queryForList("SELECT * FROM " + table)).toList());

        jdbc.update("""
                INSERT INTO orders (customer_id, restaurant_id, created_at, status)
                VALUES (41, 11, '2026-11-29 12:00:00.123456', 'PENDING')
                """);
        jdbc.update("INSERT INTO order_items (order_id, dish_id, quantity) VALUES (1, 31, 2)");
        assertEquals(2, jdbc.queryForObject("SELECT quantity FROM order_items WHERE dish_id = 31", Integer.class));
    }

    private static String showCreate(JdbcTemplate jdbc, String table) {
        return jdbc.queryForObject("SHOW CREATE TABLE " + table, (rs, row) -> rs.getString(2));
    }

    private static void insertLegacyFixtures(JdbcTemplate jdbc) {
        jdbc.update("""
                INSERT INTO restaurants (id, owner_id, phone_number, logo_url, address, name, nit)
                VALUES (11, 92, '+573000000000', 'https://example.com/logo.png', 'Main Street', 'Bambú', '0012345')
                """);
        jdbc.update("INSERT INTO categories (id, name, description) VALUES (21, 'FAST_FOOD', 'Fast food dishes')");
        jdbc.update("""
                INSERT INTO dishes (id, active, price, category_id, restaurant_id, description, image_url, name)
                VALUES (31, 1, 15000, 21, 11, 'Dish description', 'https://example.com/dish.png', 'Burger')
                """);
        jdbc.update("INSERT INTO restaurant_employees (id, employee_id, restaurant_id) VALUES (51, 61, 11)");
    }
}
