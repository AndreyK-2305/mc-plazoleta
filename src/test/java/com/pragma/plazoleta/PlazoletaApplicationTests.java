package com.pragma.plazoleta;

import com.pragma.plazoleta.support.TestJwt;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Testcontainers
@ContextConfiguration(initializers = TestJwt.Initializer.class)
@SpringBootTest(properties = "spring.datasource.password=")
class PlazoletaApplicationTests {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.4");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void contextLoadsAndConnectsToMySql() {
        assertEquals(1, jdbcTemplate.queryForObject("SELECT 1", Integer.class));
    }
}
