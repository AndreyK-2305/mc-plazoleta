package com.pragma.plazoleta.infrastructure.out.feign.adapter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pragma.plazoleta.domain.exception.NotificationIntegrationException;
import com.pragma.plazoleta.domain.spi.ICustomerContactPort;
import com.pragma.plazoleta.domain.spi.IMessagingServicePort;
import com.pragma.plazoleta.domain.spi.IUserServiceClientPort;
import com.pragma.plazoleta.support.TestJwt;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import org.testcontainers.containers.MySQLContainer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.password=",
        "orders.notifications.enabled=false"
})
@ContextConfiguration(initializers = TestJwt.Initializer.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class NotificationFeignIntegrationTest {

    private static final Long CUSTOMER_ID = 71L;
    private static final Long ORDER_ID = 12L;

    private static final String PHONE_NUMBER = "3001234567";
    private static final String PIN = "038192";

    private static final UUID NOTIFICATION_ID =
            UUID.fromString(
                    "6e2146dd-63d4-4490-88e5-8cb8d37b4ae1"
            );

    private static final String MESSAGE_SID =
            "SM0123456789abcdef0123456789abcdef";

    private static final String CUSTOMER_CONTACT_TOKEN =
            "fixture-customer-contact-token";

    private static final String MESSAGING_TOKEN =
            "fixture-messaging-token";

    private static final String EMPLOYEE_SERVICE_TOKEN =
            "fixture-employee-service-token";

    private static final StubResponse CONTACT_RESPONSE =
            new StubResponse(
                    200,
                    """
                    {
                        "customerId": 71,
                        "phoneNumber": "3001234567"
                    }
                    """,
                    null
            );

    private static final StubResponse MESSAGING_RESPONSE =
            new StubResponse(
                    200,
                    """
                    {
                        "messageSid": "SM0123456789abcdef0123456789abcdef",
                        "status": "queued"
                    }
                    """,
                    null
            );

    private static final StubServer USERS =
            new StubServer(CONTACT_RESPONSE);

    private static final StubServer MESSAGING =
            new StubServer(MESSAGING_RESPONSE);

    @TestConfiguration(proxyBeanMethods = false)
    static class MySqlConfiguration {

        @Bean
        @ServiceConnection
        MySQLContainer<?> mysql() {
            return new MySQLContainer<>("mysql:8.4");
        }
    }

    @DynamicPropertySource
    static void configureServices(
            DynamicPropertyRegistry registry
    ) {

        registry.add(
                "services.users.url",
                USERS::baseUrl
        );

        registry.add(
                "services.users.customer-contact-token",
                () -> CUSTOMER_CONTACT_TOKEN
        );

        registry.add(
                "services.users.internal-token",
                () -> EMPLOYEE_SERVICE_TOKEN
        );

        registry.add(
                "services.messaging.url",
                MESSAGING::baseUrl
        );

        registry.add(
                "services.messaging.internal-token",
                () -> MESSAGING_TOKEN
        );
    }

    @Autowired
    private ICustomerContactPort customerContactPort;

    @Autowired
    private IMessagingServicePort messagingServicePort;

    @Autowired
    private IUserServiceClientPort userServiceClientPort;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private ObjectMapper json;

    @BeforeEach
    void prepareFixtures() {

        USERS.reset(CONTACT_RESPONSE);

        MESSAGING.reset(MESSAGING_RESPONSE);

        SecurityContextHolder.clearContext();
    }

    @AfterAll
    static void stopServers() {

        USERS.stop();

        MESSAGING.stop();
    }

    // ==========================================
    // CUSTOMER CONTACT HTTP CONTRACT
    // ==========================================

    @Test
    void shouldRequestCustomerContactUsingInternalCredential() {

        String phoneNumber =
                customerContactPort.getCustomerPhoneNumber(
                        CUSTOMER_ID
                );

        assertEquals(PHONE_NUMBER, phoneNumber);

        RecordedRequest request = USERS.onlyRequest();

        assertEquals("GET", request.method());

        assertEquals(
                "/internal/customers/71/contact",
                request.path()
        );

        assertEquals(
                List.of(CUSTOMER_CONTACT_TOKEN),
                request.serviceTokens()
        );

        assertTrue(request.authorization().isEmpty());

        assertEquals("", request.body());

        assertTrue(MESSAGING.requests.isEmpty());
    }

    @Test
    void shouldPreserveInternationalPhoneNumber() {

        USERS.respond(
                200,
                """
                {
                    "customerId": 71,
                    "phoneNumber": "+573001234567"
                }
                """
        );

        assertEquals(
                "+573001234567",
                customerContactPort.getCustomerPhoneNumber(
                        CUSTOMER_ID
                )
        );

        USERS.onlyRequest();
    }

    @Test
    void shouldRejectContactForDifferentCustomer() {

        USERS.respond(
                200,
                """
                {
                    "customerId": 99,
                    "phoneNumber": "3001234567"
                }
                """
        );

        NotificationIntegrationException failure =
                assertThrows(
                        NotificationIntegrationException.class,
                        () -> customerContactPort
                                .getCustomerPhoneNumber(CUSTOMER_ID)
                );

        assertFalse(failure.isRetryable());

        USERS.onlyRequest();
    }

    // ==========================================
    // MESSAGING HTTP CONTRACT
    // ==========================================

    @Test
    void shouldSendCompleteOrderReadyJson()
            throws Exception {

        String result = sendNotification();

        assertEquals(MESSAGE_SID, result);

        RecordedRequest request =
                MESSAGING.onlyRequest();

        assertEquals("POST", request.method());

        assertEquals(
                "/internal/messages/order-ready",
                request.path()
        );

        assertEquals(
                List.of(MESSAGING_TOKEN),
                request.serviceTokens()
        );

        assertTrue(
                request.authorization().isEmpty()
        );

        assertNotNull(request.contentType());

        assertTrue(
                request.contentType()
                        .startsWith("application/json")
        );

        var body = json.readTree(request.body());

        assertEquals(4, body.size());

        assertEquals(
                NOTIFICATION_ID.toString(),
                body.path("notificationId").asText()
        );

        assertTrue(
                body.path("orderId").isIntegralNumber()
        );

        assertEquals(
                ORDER_ID.longValue(),
                body.path("orderId").asLong()
        );

        assertTrue(
                body.path("phoneNumber").isTextual()
        );

        assertEquals(
                PHONE_NUMBER,
                body.path("phoneNumber").asText()
        );

        assertTrue(
                body.path("pin").isTextual()
        );

        assertEquals(
                PIN,
                body.path("pin").asText()
        );

        assertTrue(USERS.requests.isEmpty());
    }

    @Test
    void shouldRejectMessagingResponseWithoutProviderId() {

        MESSAGING.respond(
                200,
                """
                {
                    "status": "queued"
                }
                """
        );

        NotificationIntegrationException failure =
                assertThrows(
                        NotificationIntegrationException.class,
                        this::sendNotification
                );

        assertFalse(failure.isRetryable());

        MESSAGING.onlyRequest();
    }

    @Test
    void shouldPreserveNotificationIdAndPinAcrossRequests()
            throws Exception {

        assertEquals(MESSAGE_SID, sendNotification());

        assertEquals(MESSAGE_SID, sendNotification());

        assertEquals(2, MESSAGING.requests.size());

        var requests = List.copyOf(MESSAGING.requests);

        var first = json.readTree(
                requests.get(0).body()
        );

        var second = json.readTree(
                requests.get(1).body()
        );

        assertEquals(first, second);

        assertEquals(
                NOTIFICATION_ID.toString(),
                second.path("notificationId").asText()
        );

        assertEquals(
                PIN,
                second.path("pin").asText()
        );
    }

    // ==========================================
    // CREDENTIAL ISOLATION
    // ==========================================

    @Test
    void shouldKeepCredentialsIsolatedAndNotForwardEmployeeJwt() {

        String token = TestJwt.token(
                "EMPLOYEE",
                91L
        );

        authenticateEmployee(token);

        try {

            assertEquals(
                    PHONE_NUMBER,
                    customerContactPort
                            .getCustomerPhoneNumber(CUSTOMER_ID)
            );

            assertEquals(
                    MESSAGE_SID,
                    sendNotification()
            );

            RecordedRequest usersRequest =
                    USERS.onlyRequest();

            RecordedRequest messagingRequest =
                    MESSAGING.onlyRequest();

            assertEquals(
                    List.of(CUSTOMER_CONTACT_TOKEN),
                    usersRequest.serviceTokens()
            );

            assertEquals(
                    List.of(MESSAGING_TOKEN),
                    messagingRequest.serviceTokens()
            );

            assertTrue(
                    usersRequest.authorization().isEmpty()
            );

            assertTrue(
                    messagingRequest.authorization().isEmpty()
            );

            assertFalse(
                    usersRequest.serviceTokens()
                            .contains(EMPLOYEE_SERVICE_TOKEN)
            );

            assertFalse(
                    messagingRequest.serviceTokens()
                            .contains(EMPLOYEE_SERVICE_TOKEN)
            );

        } finally {

            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void shouldPreserveJwtBehaviorOfExistingUserRoleClient() {

        USERS.respond(
                200,
                """
                {
                    "role": "OWNER"
                }
                """
        );

        String token = TestJwt.token(
                "EMPLOYEE",
                91L
        );

        authenticateEmployee(token);

        try {

            assertEquals(
                    "OWNER",
                    userServiceClientPort
                            .findRoleByUserId(10L)
                            .orElseThrow()
            );

            RecordedRequest request =
                    USERS.onlyRequest();

            assertEquals("GET", request.method());

            assertEquals(
                    "/users/10/role",
                    request.path()
            );

            assertEquals(
                    List.of("Bearer " + token),
                    request.authorization()
            );

            assertTrue(
                    request.serviceTokens().isEmpty()
            );

        } finally {

            SecurityContextHolder.clearContext();
        }
    }

    // ==========================================
    // HTTP ERROR CLASSIFICATION
    // ==========================================

    @ParameterizedTest
    @CsvSource({
            "400, false",
            "401, false",
            "403, false",
            "404, false",
            "408, true",
            "409, false",
            "429, true",
            "500, true",
            "502, true",
            "503, true",
            "504, true"
    })
    void shouldTranslateRealUsersHttpErrorsWithoutRetrying(
            int status,
            boolean retryable
    ) {

        USERS.respond(
                status,
                """
                {
                    "message": "Sensitive remote error"
                }
                """
        );

        NotificationIntegrationException failure =
                assertThrows(
                        NotificationIntegrationException.class,
                        () -> customerContactPort
                                .getCustomerPhoneNumber(CUSTOMER_ID)
                );

        assertEquals(
                retryable,
                failure.isRetryable()
        );

        assertFalse(
                failure.getMessage()
                        .contains("Sensitive remote error")
        );

        assertNull(failure.getCause());

        USERS.onlyRequest();

        assertTrue(MESSAGING.requests.isEmpty());
    }

    @ParameterizedTest
    @CsvSource({
            "400, false",
            "401, false",
            "403, false",
            "404, false",
            "408, true",
            "409, false",
            "429, true",
            "500, true",
            "502, true",
            "503, true",
            "504, true"
    })
    void shouldTranslateRealMessagingHttpErrorsWithoutRetrying(
            int status,
            boolean retryable
    ) {

        MESSAGING.respond(
                status,
                """
                {
                    "message": "Sensitive remote error"
                }
                """
        );

        NotificationIntegrationException failure =
                assertThrows(
                        NotificationIntegrationException.class,
                        this::sendNotification
                );

        assertEquals(
                retryable,
                failure.isRetryable()
        );

        assertFalse(
                failure.getMessage()
                        .contains("Sensitive remote error")
        );

        assertNull(failure.getCause());

        MESSAGING.onlyRequest();

        assertTrue(USERS.requests.isEmpty());
    }

    // ==========================================
    // REDIRECT PROTECTION
    // ==========================================

    @Test
    void shouldNotFollowCustomerContactRedirect() {

        USERS.redirect(302);

        NotificationIntegrationException failure =
                assertThrows(
                        NotificationIntegrationException.class,
                        () -> customerContactPort
                                .getCustomerPhoneNumber(CUSTOMER_ID)
                );

        assertFalse(failure.isRetryable());

        RecordedRequest request =
                USERS.onlyRequest();

        assertEquals(
                "/internal/customers/71/contact",
                request.path()
        );
    }

    @Test
    void shouldNotFollowMessagingRedirect() {

        MESSAGING.redirect(307);

        NotificationIntegrationException failure =
                assertThrows(
                        NotificationIntegrationException.class,
                        this::sendNotification
                );

        assertFalse(failure.isRetryable());

        RecordedRequest request =
                MESSAGING.onlyRequest();

        assertEquals(
                "/internal/messages/order-ready",
                request.path()
        );
    }

    // ==========================================
    // UNEXPECTED HTTP RESPONSES
    // ==========================================

    @Test
    void shouldRejectMalformedCustomerContactJson() {

        USERS.respond(200, "{invalid-json");

        NotificationIntegrationException failure =
                assertThrows(
                        NotificationIntegrationException.class,
                        () -> customerContactPort
                                .getCustomerPhoneNumber(CUSTOMER_ID)
                );

        assertFalse(failure.isRetryable());

        USERS.onlyRequest();
    }

    @Test
    void shouldRejectMalformedMessagingJson() {

        MESSAGING.respond(200, "{invalid-json");

        NotificationIntegrationException failure =
                assertThrows(
                        NotificationIntegrationException.class,
                        this::sendNotification
                );

        assertFalse(failure.isRetryable());

        MESSAGING.onlyRequest();
    }

    @Test
    void shouldRejectUnexpectedCustomerContactStatus() {

        USERS.respond(
                202,
                CONTACT_RESPONSE.body()
        );

        NotificationIntegrationException failure =
                assertThrows(
                        NotificationIntegrationException.class,
                        () -> customerContactPort
                                .getCustomerPhoneNumber(CUSTOMER_ID)
                );

        assertFalse(failure.isRetryable());

        USERS.onlyRequest();
    }

    @Test
    void shouldRejectUnexpectedMessagingStatus() {

        MESSAGING.respond(
                201,
                MESSAGING_RESPONSE.body()
        );

        NotificationIntegrationException failure =
                assertThrows(
                        NotificationIntegrationException.class,
                        this::sendNotification
                );

        assertFalse(failure.isRetryable());

        MESSAGING.onlyRequest();
    }

    // ==========================================
    // HELPERS
    // ==========================================

    private String sendNotification() {

        return messagingServicePort.sendOrderReady(
                NOTIFICATION_ID,
                ORDER_ID,
                PHONE_NUMBER,
                PIN
        );
    }

    private void authenticateEmployee(String token) {

        var jwt = jwtDecoder.decode(token);

        var authentication =
                new JwtAuthenticationToken(
                        jwt,
                        List.of(
                                new SimpleGrantedAuthority(
                                        "ROLE_EMPLOYEE"
                                )
                        )
                );

        SecurityContextHolder.getContext()
                .setAuthentication(authentication);
    }

    // ==========================================
    // HTTP STUB INFRASTRUCTURE
    // ==========================================

    private record StubResponse(
            int status,
            String body,
            String location
    ) {
    }

    private record RecordedRequest(
            String method,
            String path,
            List<String> serviceTokens,
            List<String> authorization,
            String contentType,
            String body
    ) {
    }

    private static final class StubServer {

        private final HttpServer server;

        private final AtomicReference<StubResponse> response;

        private final ConcurrentLinkedQueue<RecordedRequest>
                requests = new ConcurrentLinkedQueue<>();

        private StubServer(StubResponse initialResponse) {

            this.response =
                    new AtomicReference<>(initialResponse);

            try {

                server = HttpServer.create(
                        new InetSocketAddress(
                                "127.0.0.1",
                                0
                        ),
                        0
                );

                server.createContext(
                        "/",
                        this::handle
                );

                server.start();

            } catch (IOException exception) {

                throw new UncheckedIOException(exception);
            }
        }

        private String baseUrl() {

            return "http://127.0.0.1:"
                    + server.getAddress().getPort();
        }

        private void reset(StubResponse initialResponse) {

            requests.clear();

            response.set(initialResponse);
        }

        private void respond(int status, String body) {

            response.set(
                    new StubResponse(
                            status,
                            body,
                            null
                    )
            );
        }

        private void redirect(int status) {

            response.set(
                    new StubResponse(
                            status,
                            "",
                            baseUrl() + "/redirect-target"
                    )
            );
        }

        private RecordedRequest onlyRequest() {

            assertEquals(
                    1,
                    requests.size(),
                    "Expected exactly one HTTP request"
            );

            return requests.element();
        }

        private void handle(HttpExchange exchange)
                throws IOException {

            try {

                String body = new String(
                        exchange.getRequestBody()
                                .readAllBytes(),
                        StandardCharsets.UTF_8
                );

                var headers =
                        exchange.getRequestHeaders();

                requests.add(
                        new RecordedRequest(
                                exchange.getRequestMethod(),

                                exchange.getRequestURI()
                                        .getPath(),

                                List.copyOf(
                                        headers.getOrDefault(
                                                "X-Service-Token",
                                                List.of()
                                        )
                                ),

                                List.copyOf(
                                        headers.getOrDefault(
                                                "Authorization",
                                                List.of()
                                        )
                                ),

                                headers.getFirst(
                                        "Content-Type"
                                ),

                                body
                        )
                );

                if ("/redirect-target".equals(
                        exchange.getRequestURI().getPath()
                )) {

                    exchange.sendResponseHeaders(
                            500,
                            -1
                    );

                    return;
                }

                StubResponse current = response.get();

                if (current.location() != null) {

                    exchange.getResponseHeaders().set(
                            "Location",
                            current.location()
                    );
                }

                exchange.getResponseHeaders().set(
                        "Content-Type",
                        "application/json"
                );

                byte[] responseBytes =
                        current.body().getBytes(
                                StandardCharsets.UTF_8
                        );

                if (responseBytes.length == 0) {

                    exchange.sendResponseHeaders(
                            current.status(),
                            -1
                    );

                    return;
                }

                exchange.sendResponseHeaders(
                        current.status(),
                        responseBytes.length
                );

                exchange.getResponseBody()
                        .write(responseBytes);

            } finally {

                exchange.close();
            }
        }

        private void stop() {

            server.stop(0);
        }
    }
}