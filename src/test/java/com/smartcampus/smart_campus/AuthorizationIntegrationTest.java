package com.smartcampus.smart_campus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.oauth2.jose.jws.SignatureAlgorithm.RS256;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.smartcampus.smart_campus.entity.UserAccountEntity;
import com.smartcampus.smart_campus.entity.UserAccountRepository;
import com.smartcampus.smart_campus.entity.UserRole;
import com.smartcampus.smart_campus.security.JwtProperties;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
class AuthorizationIntegrationTest {

    private static final Set<UserRole> ALL_ROLES =
            Set.of(UserRole.ADMIN, UserRole.FACULTY, UserRole.STUDENT);
    private static final Set<UserRole> ADMIN_ONLY = Set.of(UserRole.ADMIN);
    private static final Set<UserRole> ADMIN_AND_FACULTY =
            Set.of(UserRole.ADMIN, UserRole.FACULTY);
    private static final String ROOM_REQUEST = """
            {
              "roomNo": 9001,
              "capacity": 24,
              "className": "Authorization Test Room",
              "teachingBoard": "white board",
              "lights": 0,
              "fans": 0,
              "doors": 1,
              "windows": 1,
              "cctvs": 0,
              "projector": false,
              "floorId": 1
            }
            """;
    private static final String BOOKING_REQUEST = """
            {
              "roomId": 1,
              "title": "Authorization Test Booking",
              "startAt": "2032-01-01T10:00:00Z",
              "endAt": "2032-01-01T11:00:00Z",
              "bookedBy": "Untrusted client value"
            }
            """;
    private static final String ALLOCATION_REQUEST = """
            {"labId": 1}
            """;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtProperties jwtProperties;

    @MockitoBean
    private RoomService roomService;

    @MockitoBean
    private RoomBookingService roomBookingService;

    @MockitoBean
    private EquipmentAllocationService equipmentAllocationService;

    private final Map<UserRole, UserAccountEntity> accounts = new EnumMap<>(UserRole.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        for (UserRole role : UserRole.values()) {
            UserAccountEntity account = new UserAccountEntity();
            account.setEmail("authorization-" + role.name().toLowerCase()
                    + "-" + UUID.randomUUID() + "@example.test");
            account.setDisplayName("Authorization Integration Test");
            account.setPasswordHash(passwordEncoder.encode("Role-Test-Password-93!"));
            account.setRole(role);
            account.setEnabled(true);
            accounts.put(role, userAccountRepository.saveAndFlush(account));
        }
    }

    @AfterEach
    void cleanUp() {
        for (UserAccountEntity account : accounts.values()) {
            userAccountRepository.deleteById(account.getId());
        }
        accounts.clear();
    }

    @Test
    void everyBusinessEndpointEnforcesTheApprovedRoleMatrix() throws Exception {
        List<EndpointCase> endpoints = endpointCases();
        for (UserRole role : UserRole.values()) {
            String token = issueToken(accounts.get(role));
            for (EndpointCase endpoint : endpoints) {
                var result = mockMvc.perform(endpoint.request().get()
                        .header("Authorization", "Bearer " + token));
                var response = result.andReturn();
                int statusCode = response.getResponse().getStatus();
                if (endpoint.allowedRoles().contains(role)) {
                    assertTrue(
                            statusCode >= 200 && statusCode < 300,
                            endpoint.name() + " should allow " + role + " but returned "
                                    + statusCode);
                } else {
                    assertEquals(
                            403,
                            statusCode,
                            endpoint.name() + " should deny " + role);
                    Integer responseStatus = JsonPath.read(
                            response.getResponse().getContentAsString(), "$.status");
                    assertEquals(403, responseStatus.intValue());
                    assertEquals(
                            "Access is denied.",
                            JsonPath.read(response.getResponse().getContentAsString(), "$.message"));
                }
            }
        }
    }

    @Test
    void missingAndInvalidTokensRemainUnauthorized() throws Exception {
        mockMvc.perform(get("/api/rooms"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        mockMvc.perform(get("/api/rooms")
                        .header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    private List<EndpointCase> endpointCases() {
        List<EndpointCase> endpoints = new ArrayList<>();
        endpoints.add(new EndpointCase(
                "list rooms", () -> get("/api/rooms"), ALL_ROLES));
        endpoints.add(new EndpointCase(
                "search available rooms",
                () -> get("/api/rooms/available")
                        .queryParam("startAt", "2032-01-01T10:00:00Z")
                        .queryParam("endAt", "2032-01-01T11:00:00Z"),
                ALL_ROLES));
        endpoints.add(new EndpointCase(
                "create room",
                () -> post("/api/rooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ROOM_REQUEST),
                ADMIN_ONLY));
        endpoints.add(new EndpointCase(
                "update room",
                () -> put("/api/rooms/9001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ROOM_REQUEST),
                ADMIN_ONLY));
        endpoints.add(new EndpointCase(
                "delete room", () -> delete("/api/rooms/9001"), ADMIN_ONLY));

        endpoints.add(new EndpointCase(
                "create booking",
                () -> post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BOOKING_REQUEST),
                ADMIN_ONLY));
        endpoints.add(new EndpointCase(
                "view booking",
                () -> get("/api/bookings/1"),
                ADMIN_ONLY));
        endpoints.add(new EndpointCase(
                "cancel booking",
                () -> post("/api/bookings/1/cancel"),
                ADMIN_ONLY));
        endpoints.add(new EndpointCase(
                "reschedule booking",
                () -> put("/api/bookings/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BOOKING_REQUEST),
                ADMIN_ONLY));
        endpoints.add(new EndpointCase(
                "view room booking history",
                () -> get("/api/rooms/1/bookings"),
                ADMIN_ONLY));
        endpoints.add(new EndpointCase(
                "check room availability",
                () -> get("/api/rooms/1/availability")
                        .queryParam("startAt", "2032-01-01T10:00:00Z")
                        .queryParam("endAt", "2032-01-01T11:00:00Z"),
                ALL_ROLES));

        endpoints.add(new EndpointCase(
                "delete equipment",
                () -> delete("/api/equipment/1"),
                ADMIN_ONLY));
        endpoints.add(new EndpointCase(
                "assign equipment",
                () -> post("/api/equipment/1/allocations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ALLOCATION_REQUEST),
                ADMIN_ONLY));
        endpoints.add(new EndpointCase(
                "transfer equipment",
                () -> post("/api/equipment/1/allocations/transfer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ALLOCATION_REQUEST),
                ADMIN_ONLY));
        endpoints.add(new EndpointCase(
                "return equipment",
                () -> post("/api/equipment/1/allocations/return"),
                ADMIN_ONLY));
        endpoints.add(new EndpointCase(
                "view current equipment allocation",
                () -> get("/api/equipment/1/allocations/current"),
                ADMIN_ONLY));
        endpoints.add(new EndpointCase(
                "view equipment allocation history",
                () -> get("/api/equipment/1/allocations"),
                ADMIN_ONLY));
        endpoints.add(new EndpointCase(
                "view laboratory equipment",
                () -> get("/api/labs/1/equipment"),
                ADMIN_AND_FACULTY));
        return endpoints;
    }

    private String issueToken(UserAccountEntity account) {
        Instant issuedAt = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(jwtProperties.getIssuer())
                .subject(account.getId().toString())
                .audience(List.of(jwtProperties.getAudience()))
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plusSeconds(900))
                .claim("role", account.getRole().name())
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(RS256).keyId(jwtProperties.getKeyId()).build(),
                claims)).getTokenValue();
    }

    private record EndpointCase(
            String name,
            Supplier<MockHttpServletRequestBuilder> request,
            Set<UserRole> allowedRoles) {
    }
}
