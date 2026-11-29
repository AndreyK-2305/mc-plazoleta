package com.pragma.plazoleta.infrastructure.input.rest;

import com.pragma.plazoleta.infrastructure.configuration.CategoryInitializer;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.DishEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.ICategoryRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IDishRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import com.pragma.plazoleta.support.TestJwt;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.MySQLContainer;

import java.sql.SQLException;
import java.time.Instant;
import java.util.Date;
import java.util.stream.Stream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "services.users.url=http://127.0.0.1:1"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ContextConfiguration(initializers = TestJwt.Initializer.class)
class DishCreationIntegrationTest {

    private static final long UNKNOWN_ID = Long.MAX_VALUE;
    private static final long CLIENT_SUPPLIED_ID = 100_000L;

    @TestConfiguration(proxyBeanMethods = false)
    static class MySqlTestConfiguration {

        @Bean
        @ServiceConnection
        MySQLContainer<?> mysql() {
            return new MySQLContainer<>("mysql:8.4");
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IDishRepository dishRepository;

    @Autowired
    private IRestaurantRepository restaurantRepository;

    @Autowired
    private ICategoryRepository categoryRepository;

    @Autowired
    private CategoryInitializer categoryInitializer;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long restaurantId;
    private long categoryId;

    @BeforeEach
    void prepareFixtures() {
        dishRepository.deleteAllInBatch();
        restaurantRepository.deleteAllInBatch();
        RestaurantEntity restaurant = restaurantRepository.saveAndFlush(new RestaurantEntity(
                null, "Test Restaurant", "000123456", "Main Street", "+573000000000",
                "https://example.com/logo.png", 1L));
        restaurantId = restaurant.getId();
        categoryId = jdbcTemplate.queryForObject(
                "SELECT id FROM categories WHERE name = 'FAST_FOOD'", Long.class);
    }

    @Test
    void shouldPersistAllFieldsWithExistingReferencesAndServerControlledState() throws Exception {
        long categoryCount = categoryRepository.count();

        submit("15000", restaurantId, categoryId)
                .andExpect(status().isCreated())
                .andExpect(content().string(""));

        assertEquals(1L, dishRepository.count());
        DishEntity dish = dishRepository.findAll().getFirst();
        assertNotNull(dish.getId());
        assertNotEquals(CLIENT_SUPPLIED_ID, dish.getId());
        assertEquals("Hamburger", dish.getName());
        assertEquals(15000, dish.getPrice());
        assertEquals("Classic hamburger", dish.getDescription());
        assertEquals("https://example.com/hamburger.png", dish.getImageUrl());
        assertTrue(dish.isActive());
        assertEquals(restaurantId, jdbcTemplate.queryForObject(
                "SELECT restaurant_id FROM dishes WHERE id = ?", Long.class, dish.getId()));
        assertEquals(categoryId, jdbcTemplate.queryForObject(
                "SELECT category_id FROM dishes WHERE id = ?", Long.class, dish.getId()));
        assertEquals(1L, restaurantRepository.count());
        assertEquals(categoryCount, categoryRepository.count());
    }

    @ParameterizedTest
    @CsvSource({"true, Restaurant not found", "false, Category not found"})
    void shouldRejectMissingReferencesWithoutInsertingDish(boolean missingRestaurant, String message) throws Exception {
        submit("15000", missingRestaurant ? UNKNOWN_ID : restaurantId, missingRestaurant ? categoryId : UNKNOWN_ID)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(message));

        assertEquals(0L, dishRepository.count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "0", "-1", "15000.9", "\"15000\""})
    void shouldRejectInvalidPricesWithoutInsertingDish(String priceJson) throws Exception {
        submit(priceJson, restaurantId, categoryId).andExpect(status().isBadRequest());

        assertEquals(0L, dishRepository.count());
    }

    @Test
    void shouldCreateRequiredColumnsWithExpectedTypes() {
        assertEquals(Map.of(
                "id", "bigint",
                "name", "varchar(255)",
                "price", "int",
                "description", "varchar(1000)",
                "image_url", "varchar(2048)",
                "restaurant_id", "bigint",
                "category_id", "bigint",
                "active", "bit(1)"
        ), columnTypes("dishes"));
        assertEquals(Map.of(
                "id", "bigint",
                "name", "varchar(255)",
                "description", "varchar(1000)"
        ), columnTypes("categories"));
    }

    @Test
    void shouldDeclareForeignKeysToExistingParentTables() {
        Map<String, String> references = new HashMap<>();
        jdbcTemplate.query("""
                SELECT COLUMN_NAME, REFERENCED_TABLE_NAME, REFERENCED_COLUMN_NAME
                FROM information_schema.KEY_COLUMN_USAGE
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'dishes'
                  AND REFERENCED_TABLE_NAME IS NOT NULL
                """, row -> {
            references.put(row.getString("COLUMN_NAME"),
                    row.getString("REFERENCED_TABLE_NAME") + "." + row.getString("REFERENCED_COLUMN_NAME"));
        });

        assertEquals(Map.of("restaurant_id", "restaurants.id", "category_id", "categories.id"), references);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldRejectDirectInsertWithMissingForeignKey(boolean missingRestaurant) {
        DataIntegrityViolationException failure = assertThrows(DataIntegrityViolationException.class,
                () -> jdbcTemplate.update("""
                        INSERT INTO dishes (name, price, description, image_url, restaurant_id, category_id, active)
                        VALUES ('Hamburger', 15000, 'Classic hamburger', 'https://example.com/hamburger.png', ?, ?, TRUE)
                        """, missingRestaurant ? UNKNOWN_ID : restaurantId, missingRestaurant ? categoryId : UNKNOWN_ID));

        assertEquals(1452, assertInstanceOf(SQLException.class, failure.getMostSpecificCause()).getErrorCode());
        assertEquals(0L, dishRepository.count());
    }

    @Test
    void shouldKeepParentsWhenDeletingDish() throws Exception {
        submit("15000", restaurantId, categoryId).andExpect(status().isCreated());
        dishRepository.deleteById(dishRepository.findAll().getFirst().getId());

        assertEquals(0L, dishRepository.count());
        assertTrue(restaurantRepository.existsById(restaurantId));
        assertTrue(categoryRepository.existsById(categoryId));
    }

    @Test
    void shouldSeedCatalogAtStartupAndLeaveItUnchangedOnRepeatedInitialization() {
        List<Map<String, Object>> seeded = categoryRows();
        assertEquals(List.of("DESSERTS", "DRINKS", "FAST_FOOD", "MAIN_COURSE", "STARTERS"),
                seeded.stream().map(row -> row.get("name")).toList());

        categoryInitializer.run();
        categoryInitializer.run();

        assertEquals(seeded, categoryRows());
    }

    @Test
    void shouldPublishDishCreationAndIntegerPriceInOpenApi() throws Exception {
        String responses = "$.paths['/dishes'].post.responses";
        String properties = "$.components.schemas.DishRequestDto.properties";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(responses + "['201']").exists())
                .andExpect(jsonPath(responses + "['400']").exists())
                .andExpect(jsonPath(responses + "['404']").exists())
                .andExpect(jsonPath(properties + ".price.type").value("integer"))
                .andExpect(jsonPath(properties + ".name.maxLength").value(255))
                .andExpect(jsonPath(properties + ".description.maxLength").value(1000))
                .andExpect(jsonPath(properties + ".imageUrl.maxLength").value(2048))
                .andExpect(jsonPath(properties + ".id").doesNotExist())
                .andExpect(jsonPath(properties + ".active").doesNotExist());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "{\"price\":20000,\"description\":\"New description\"}|20000|New description",
            "{\"price\":20000}|20000|Classic hamburger",
            "{\"description\":\"New description\"}|15000|New description"
    })
    void shouldPersistOnlySuppliedUpdateFields(String json, int price, String description) throws Exception {
        long id = persistInactiveDish();
        Map<String, Object> expected = dishRow(id);
        expected.put("price", price);
        expected.put("description", description);

        update(id, json)
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertEquals(expected, dishRow(id));
        assertEquals(1L, dishRepository.count());
    }

    @Test
    void shouldIgnoreClientAttemptsToModifyOtherFields() throws Exception {
        long id = persistInactiveDish();
        Map<String, Object> expected = dishRow(id);
        expected.put("price", 20000);

        update(id, """
                {
                    "price": 20000,
                    "id": 77777,
                    "name": "Different name",
                    "imageUrl": "https://example.com/different.png",
                    "active": true,
                    "restaurantId": 77777,
                    "categoryId": 77777
                }
                """).andExpect(status().isNoContent());

        assertEquals(expected, dishRow(id));
        assertEquals(1L, dishRepository.count());
    }

    @Test
    void shouldPreserveDisjointConcurrentUpdates() throws Exception {
        long id = persistInactiveDish();
        Map<String, Object> expected = dishRow(id);
        expected.put("price", 20000);
        expected.put("description", "New description");
        CountDownLatch start = new CountDownLatch(1);

        try (var requests = Executors.newVirtualThreadPerTaskExecutor()) {
            var price = requests.submit(() -> {
                start.await();
                return update(id, "{\"price\":20000}").andReturn().getResponse().getStatus();
            });
            var description = requests.submit(() -> {
                start.await();
                return update(id, "{\"description\":\"New description\"}").andReturn().getResponse().getStatus();
            });

            start.countDown();
            assertEquals(204, price.get(30, TimeUnit.SECONDS));
            assertEquals(204, description.get(30, TimeUnit.SECONDS));
        }

        assertEquals(expected, dishRow(id));
        assertEquals(1L, dishRepository.count());
    }

    @Test
    void shouldReturnNotFoundWithoutInsertingDish() throws Exception {
        update(UNKNOWN_ID, "{\"price\":20000}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Dish not found"));

        assertEquals(0L, dishRepository.count());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "{}",
            "{\"active\":true}",
            "{\"price\":0}",
            "{\"price\":-1}",
            "{\"price\":15000.9}",
            "{\"price\":\"15000\"}",
            "{\"price\":2147483648}",
            "{\"price\":null,\"description\":\"New description\"}",
            "{\"price\":20000,\"description\":null}",
            "{\"price\":20000,\"description\":\" \"}",
            "{\"description\":123}"
    })
    void shouldRejectInvalidUpdatesWithoutChangingStoredDish(String json) throws Exception {
        long id = persistInactiveDish();
        Map<String, Object> before = dishRow(id);

        update(id, json).andExpect(status().isBadRequest());

        assertEquals(before, dishRow(id));
        assertEquals(1L, dishRepository.count());
    }

    @Test
    void shouldRejectDescriptionAboveStorageLimitWithoutChangingDish() throws Exception {
        long id = persistInactiveDish();
        Map<String, Object> before = dishRow(id);

        update(id, "{\"description\":\"" + "a".repeat(1001) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.description").value("Description must not exceed 1000 characters"));

        assertEquals(before, dishRow(id));
    }

    @Test
    void shouldPublishDishPatchWithoutRemovingCreationEndpoints() throws Exception {
        String operation = "$.paths['/dishes/{id}'].patch";
        String properties = "$.components.schemas.DishUpdateRequestDto.properties";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/dishes'].post").exists())
                .andExpect(jsonPath("$.paths['/restaurants'].post").exists())
                .andExpect(jsonPath(operation + ".parameters[0].name").value("id"))
                .andExpect(jsonPath(operation + ".parameters[0].in").value("path"))
                .andExpect(jsonPath(operation + ".parameters[0].required").value(true))
                .andExpect(jsonPath(operation + ".responses['204']").exists())
                .andExpect(jsonPath(operation + ".responses['400']").exists())
                .andExpect(jsonPath(operation + ".responses['401']").exists())
                .andExpect(jsonPath(operation + ".responses['403']").exists())
                .andExpect(jsonPath(operation + ".responses['404']").exists())
                .andExpect(jsonPath(operation + ".security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath(properties + ".price.type").value("integer"))
                .andExpect(jsonPath(properties + ".description.type").value("string"))
                .andExpect(jsonPath(properties + ".description.maxLength").value(1000))
                .andExpect(jsonPath(properties + ".name").doesNotExist())
                .andExpect(jsonPath(properties + ".active").doesNotExist());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidTokens")
    void shouldRejectInvalidJwtBeforePersisting(String scenario, String token) throws Exception {
        submit("15000", restaurantId, categoryId, token).andExpect(status().isUnauthorized());
        assertEquals(0L, dishRepository.count());
    }

    static Stream<Arguments> invalidTokens() {
        return Stream.of(
                Arguments.of("tampered signature", TestJwt.tampered()),
                Arguments.of("untrusted RSA key", TestJwt.wrongKey()),
                Arguments.of("expired", TestJwt.token(c -> c.expirationTime(Date.from(Instant.now().minusSeconds(120))))),
                Arguments.of("missing expiration", TestJwt.token(c -> c.expirationTime(null))),
                Arguments.of("wrong issuer", TestJwt.token(c -> c.issuer("another-service"))),
                Arguments.of("wrong audience", TestJwt.token(c -> c.audience("another-api"))),
                Arguments.of("missing role", TestJwt.token(c -> c.claim("role", null))),
                Arguments.of("invalid role", TestJwt.token(c -> c.claim("role", "MANAGER"))),
                Arguments.of("malformed role", TestJwt.token(c -> c.claim("role", List.of("OWNER")))),
                Arguments.of("missing subject", TestJwt.token(c -> c.subject(null))),
                Arguments.of("non-numeric subject", TestJwt.token(c -> c.subject("owner"))),
                Arguments.of("negative subject", TestJwt.token(c -> c.subject("-1"))),
                Arguments.of("zero subject", TestJwt.token(c -> c.subject("0"))),
                Arguments.of("subject above Long range", TestJwt.token(c -> c.subject("9223372036854775808"))),
                Arguments.of("malformed token", "not-a-jwt"),
                Arguments.of("unauthorized RSA algorithm", TestJwt.rs512()),
                Arguments.of("unauthorized symmetric algorithm", TestJwt.hs256())
        );
    }

    @ParameterizedTest
    @CsvSource({"ADMIN, 403", "EMPLOYEE, 403", "CUSTOMER, 403", "ANONYMOUS, 401"})
    void shouldRequireOwnerRoleOnBothDishEndpoints(String role, int code) throws Exception {
        long id = persistInactiveDish();
        Map<String, Object> before = dishRow(id);
        String token = "ANONYMOUS".equals(role) ? null : TestJwt.token(role, 1L);

        submit("15000", restaurantId, categoryId, token).andExpect(status().is(code));
        mockMvc.perform(bearer(patch("/dishes/{id}", id), token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"price\":20000}"))
                .andExpect(status().is(code));

        assertEquals(before, dishRow(id));
        assertEquals(1L, dishRepository.count());
    }

    @Test
    void shouldUseJwtSubjectAndPersistedRestaurantInsteadOfBodyFields() throws Exception {
        RestaurantEntity other = restaurantRepository.saveAndFlush(new RestaurantEntity(
                null, "Other Test Restaurant", "000654321", "Main Street", "+573000000000",
                "https://example.com/logo.png", 2L));
        long id = persistInactiveDish();
        Map<String, Object> before = dishRow(id);
        String otherOwner = TestJwt.token("OWNER", 2L);

        // The POST payload claims ownerId 1, while the bearer identifies owner 2.
        submit("15000", restaurantId, categoryId, otherOwner)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You do not own this restaurant"));
        mockMvc.perform(bearer(patch("/dishes/{id}", id), otherOwner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"price":20000,"ownerId":1,"restaurantId":%d}
                                """.formatted(other.getId())))
                .andExpect(status().isForbidden());

        assertEquals(before, dishRow(id));
        assertEquals(1L, dishRepository.count());
        submit("15000", other.getId(), categoryId, otherOwner).andExpect(status().isCreated());
        assertEquals(2L, dishRepository.count());
    }

    @Test
    void shouldDenyEndpointsWithoutAnExplicitPermission() throws Exception {
        mockMvc.perform(bearer(get("/dishes"), TestJwt.token("OWNER", 1L)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/dishes")).andExpect(status().isUnauthorized());
    }

    private static MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder request, String token) {
        return token == null ? request : request.header("Authorization", "Bearer " + token);
    }

    @ParameterizedTest
    @CsvSource({"true, false", "false, true"})
    void shouldPersistOnlyTheRequestedStatusAndAcceptAnIdenticalRetry(boolean initial, boolean active) throws Exception {
        long id = persistDish(initial);
        Map<String, Object> expected = dishRow(id);
        expected.put("active", active);
        String owner = TestJwt.token("OWNER", 1L);
        String body = "{\"active\":" + active + "}";

        changeStatus(id, body, owner).andExpect(status().isNoContent()).andExpect(content().string(""));
        assertEquals(expected, dishRow(id));
        changeStatus(id, body, owner).andExpect(status().isNoContent()).andExpect(content().string(""));

        assertEquals(expected, dishRow(id));
        assertEquals(1L, dishRepository.count());
    }

    @Test
    void shouldRejectForeignOwnerAndKeepStoredDish() throws Exception {
        restaurantRepository.saveAndFlush(new RestaurantEntity(
                null, "Other Restaurant", "00000077", "Other Street", "+573000000000",
                "https://example.com/other.png", 2L));
        long id = persistInactiveDish();
        Map<String, Object> before = dishRow(id);

        changeStatus(id, "{\"active\":true}", TestJwt.token("OWNER", 2L))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You do not own this restaurant"));

        assertEquals(before, dishRow(id));
    }

    @Test
    void shouldReturnNotFoundWhenDishForStatusChangeDoesNotExist() throws Exception {
        changeStatus(UNKNOWN_ID, "{\"active\":true}", TestJwt.token("OWNER", 1L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Dish not found"));

        assertEquals(0L, dishRepository.count());
    }

    @ParameterizedTest
    @CsvSource({"ADMIN, 403", "EMPLOYEE, 403", "CUSTOMER, 403", "ANONYMOUS, 401", "INVALID, 401"})
    void shouldRejectUnauthorizedStatusRequestsWithoutWriting(String role, int code) throws Exception {
        long id = persistInactiveDish();
        Map<String, Object> before = dishRow(id);
        String token = switch (role) {
            case "ANONYMOUS" -> null;
            case "INVALID" -> TestJwt.wrongKey();
            default -> TestJwt.token(role, 1L);
        };

        changeStatus(id, "{\"active\":true}", token).andExpect(status().is(code));

        assertEquals(before, dishRow(id));
    }

    @Test
    void shouldRejectMixedStatusAndPricePayloadAndKeepStoredDish() throws Exception {
        long id = persistInactiveDish();
        Map<String, Object> before = dishRow(id);

        changeStatus(id, "{\"active\":true,\"price\":20000}", TestJwt.token("OWNER", 1L))
                .andExpect(status().isBadRequest());
        update(id, "{\"active\":true}").andExpect(status().isBadRequest());

        assertEquals(before, dishRow(id));
    }

    @Test
    void shouldKeepStatusPriceAndDescriptionAcrossConcurrentPatches() throws Exception {
        long id = persistInactiveDish();
        Map<String, Object> expected = dishRow(id);
        expected.put("active", true);
        expected.put("price", 20000);
        expected.put("description", "Updated while enabling the dish");
        CountDownLatch start = new CountDownLatch(1);
        String owner = TestJwt.token("OWNER", 1L);

        try (var requests = Executors.newVirtualThreadPerTaskExecutor()) {
            var changeStatus = requests.submit(() -> {
                start.await();
                return changeStatus(id, "{\"active\":true}", owner).andReturn().getResponse().getStatus();
            });
            var changeDetails = requests.submit(() -> {
                start.await();
                return update(id, "{\"price\":20000,\"description\":\"Updated while enabling the dish\"}")
                        .andReturn().getResponse().getStatus();
            });

            start.countDown();
            assertEquals(204, changeStatus.get(30, TimeUnit.SECONDS));
            assertEquals(204, changeDetails.get(30, TimeUnit.SECONDS));
        }

        assertEquals(expected, dishRow(id));
        assertEquals(1L, dishRepository.count());
    }

    @Test
    void shouldPublishStrictStatusRequestWithBothExamplesInOpenApi() throws Exception {
        String operation = "$.paths['/dishes/{id}/status'].patch";
        String examples = operation + ".requestBody.content['application/json'].examples";
        String schema = "$.components.schemas.DishStatusRequestDto";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(operation + ".security[0].bearerAuth").exists())
                .andExpect(jsonPath(operation + ".responses['204']").exists())
                .andExpect(jsonPath(operation + ".responses['400']").exists())
                .andExpect(jsonPath(operation + ".responses['401']").exists())
                .andExpect(jsonPath(operation + ".responses['403']").exists())
                .andExpect(jsonPath(operation + ".responses['404']").exists())
                .andExpect(jsonPath(examples + ".Disable.value.active").value(false))
                .andExpect(jsonPath(examples + ".Enable.value.active").value(true))
                .andExpect(jsonPath(schema + ".properties.active.type").value("boolean"))
                .andExpect(jsonPath(schema + ".required[0]").value("active"))
                .andExpect(jsonPath(schema + ".additionalProperties").value(false));
    }

    private ResultActions changeStatus(long id, String json, String token) throws Exception {
        return mockMvc.perform(bearer(patch("/dishes/{id}/status", id), token)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private long persistInactiveDish() {
        return persistDish(false);
    }

    private long persistDish(boolean active) {
        return dishRepository.saveAndFlush(new DishEntity(null, "Hamburger", 15000, "Classic hamburger",
                "https://example.com/hamburger.png", restaurantRepository.findById(restaurantId).orElseThrow(),
                categoryRepository.findById(categoryId).orElseThrow(), active)).getId();
    }

    private Map<String, Object> dishRow(long id) {
        return jdbcTemplate.queryForMap("""
                SELECT id, name, price, description, image_url, restaurant_id, category_id, active
                FROM dishes WHERE id = ?
                """, id);
    }

    private ResultActions update(long id, String json) throws Exception {
        return mockMvc.perform(patch("/dishes/{id}", id).header("Authorization", "Bearer " + TestJwt.token("OWNER", 1L)).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private List<Map<String, Object>> categoryRows() {
        return jdbcTemplate.queryForList("SELECT id, name, description FROM categories ORDER BY name");
    }

    private Map<String, String> columnTypes(String table) {
        Map<String, String> types = new HashMap<>();
        jdbcTemplate.query("""
                SELECT COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE
                FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ?
                """, row -> {
            String name = row.getString("COLUMN_NAME");
            assertEquals("NO", row.getString("IS_NULLABLE"), name);
            types.put(name, row.getString("COLUMN_TYPE"));
        }, table);
        return types;
    }

    private ResultActions submit(String priceJson, long restaurantId, long categoryId) throws Exception {
        return submit(priceJson, restaurantId, categoryId, TestJwt.token("OWNER", 1L));
    }

    private ResultActions submit(String priceJson, long restaurantId, long categoryId, String token) throws Exception {
        return mockMvc.perform(bearer(post("/dishes"), token).contentType(MediaType.APPLICATION_JSON).content("""
                {
                    "id": %d,
                    "name": "Hamburger",
                    "price": %s,
                    "description": "Classic hamburger",
                    "imageUrl": "https://example.com/hamburger.png",
                    "restaurantId": %d,
                    "categoryId": %d,
                    "ownerId": 1,
                    "active": false
                }
                """.formatted(CLIENT_SUPPLIED_ID, priceJson, restaurantId, categoryId)));
    }
}
