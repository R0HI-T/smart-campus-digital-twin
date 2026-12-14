package com.smartcampus.smart_campus;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.oauth2.jose.jws.SignatureAlgorithm.RS256;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.smartcampus.smart_campus.dto.LoginRequest;
import com.smartcampus.smart_campus.entity.UserAccountEntity;
import com.smartcampus.smart_campus.entity.UserAccountRepository;
import com.smartcampus.smart_campus.entity.UserRole;
import com.smartcampus.smart_campus.entity.RoomRepository;
import com.smartcampus.smart_campus.security.JwtProperties;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
class AuthenticationIntegrationTest {

    private static final String TEST_PASSWORD = "Local-Test-Password-93!";

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private JwtProperties jwtProperties;

    @Test
    void persistsOnlyBcryptPasswordHashAndNormalizesEmail() {
        UserAccountEntity account = newAccount("  Test.User@Example.COM  ", true);
        try {
            UserAccountEntity persisted = userAccountRepository.saveAndFlush(account);

            assertNotEquals(TEST_PASSWORD, persisted.getPasswordHash());
            assertTrue(passwordEncoder.matches(TEST_PASSWORD, persisted.getPasswordHash()));
            org.junit.jupiter.api.Assertions.assertEquals(
                    "test.user@example.com", persisted.getEmail());
            org.junit.jupiter.api.Assertions.assertNotNull(persisted.getCreatedAt());
            org.junit.jupiter.api.Assertions.assertNotNull(persisted.getUpdatedAt());
        } finally {
            deleteAccount(account);
        }
    }

    @Test
    void rejectsDuplicateEmailsAfterNormalization() {
        UserAccountEntity first = newAccount(uniqueEmail(), true);
        userAccountRepository.saveAndFlush(first);
        UserAccountEntity duplicate = newAccount(
                "  " + first.getEmail().toUpperCase(java.util.Locale.ROOT) + "  ", true);
        try {
            org.junit.jupiter.api.Assertions.assertThrows(
                    DataIntegrityViolationException.class,
                    () -> userAccountRepository.saveAndFlush(duplicate));
        } finally {
            deleteAccount(duplicate);
            deleteAccount(first);
        }
    }

    @Test
    void loginIssuesSignedJwtWithExpectedClaimsAndExpiration() throws Exception {
        UserAccountEntity account = newAccount(uniqueEmail(), true);
        userAccountRepository.saveAndFlush(account);
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        try {
            String body = mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginJson(
                                    "  " + account.getEmail().toUpperCase(java.util.Locale.ROOT)
                                            + "  ",
                                    TEST_PASSWORD)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.tokenType").value("Bearer"))
                    .andExpect(jsonPath("$.expiresIn").value(900))
                    .andExpect(jsonPath("$.passwordHash").doesNotExist())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            String token = JsonPath.read(body, "$.accessToken");
            Instant responseExpiry = Instant.parse(JsonPath.read(body, "$.expiresAt"));
            var decoded = jwtDecoder.decode(token);
            org.junit.jupiter.api.Assertions.assertEquals(
                    account.getId().toString(), decoded.getSubject());
            org.junit.jupiter.api.Assertions.assertEquals(
                    jwtProperties.getIssuer(), decoded.getIssuer().toString());
            org.junit.jupiter.api.Assertions.assertEquals(
                    List.of(jwtProperties.getAudience()), decoded.getAudience());
            org.junit.jupiter.api.Assertions.assertEquals(
                    account.getRole().name(), decoded.getClaimAsString("role"));
            org.junit.jupiter.api.Assertions.assertEquals(responseExpiry, decoded.getExpiresAt());
            org.junit.jupiter.api.Assertions.assertNotNull(decoded.getIssuedAt());
        } finally {
            deleteAccount(account);
        }
    }

    @Test
    void invalidPasswordAndUnknownEmailHaveSameUnauthorizedResponse() throws Exception {
        UserAccountEntity account = newAccount(uniqueEmail(), true);
        userAccountRepository.saveAndFlush(account);
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        try {
            assertInvalidLogin(mockMvc, account.getEmail(), "incorrect-password");
            assertInvalidLogin(mockMvc, uniqueEmail(), TEST_PASSWORD);
        } finally {
            deleteAccount(account);
        }
    }

    @Test
    void unknownAccountsUseTheSameFixedBcryptHashForPasswordTiming() {
        UserAccountRepository repository = org.mockito.Mockito.mock(UserAccountRepository.class);
        AuthenticationManager authenticationManager =
                org.mockito.Mockito.mock(AuthenticationManager.class);
        JwtEncoder tokenEncoder = org.mockito.Mockito.mock(JwtEncoder.class);
        PasswordEncoder encoder = org.mockito.Mockito.spy(passwordEncoder);
        when(repository.findByEmail(anyString())).thenReturn(Optional.empty());
        AuthService service = new AuthService(
                authenticationManager, repository, tokenEncoder, jwtProperties, encoder);

        org.junit.jupiter.api.Assertions.assertThrows(
                BadCredentialsException.class,
                () -> service.login(new LoginRequest("missing-one@example.test", TEST_PASSWORD)));
        org.junit.jupiter.api.Assertions.assertThrows(
                BadCredentialsException.class,
                () -> service.login(new LoginRequest("missing-two@example.test", TEST_PASSWORD)));

        org.mockito.ArgumentCaptor<String> hashCaptor =
                org.mockito.ArgumentCaptor.forClass(String.class);
        verify(encoder, times(2)).matches(eq(TEST_PASSWORD), hashCaptor.capture());
        org.junit.jupiter.api.Assertions.assertEquals(
                hashCaptor.getAllValues().get(0), hashCaptor.getAllValues().get(1));
        org.junit.jupiter.api.Assertions.assertTrue(
                hashCaptor.getValue().matches("^\\$2[aby]\\$12\\$[./A-Za-z0-9]{53}$"));
        verifyNoInteractions(authenticationManager, tokenEncoder);
    }

    @Test
    void disabledAccountsCannotLoginOrUsePreviouslyIssuedTokens() throws Exception {
        UserAccountEntity account = newAccount(uniqueEmail(), true);
        userAccountRepository.saveAndFlush(account);
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        String token = issueToken(
                account.getId(),
                account.getRole(),
                Instant.now(),
                Instant.now().plusSeconds(900),
                jwtProperties.getIssuer(),
                jwtProperties.getAudience());
        try {
            account.setEnabled(false);
            userAccountRepository.saveAndFlush(account);

            assertInvalidLogin(mockMvc, account.getEmail(), TEST_PASSWORD);
            mockMvc.perform(get("/api/rooms").header("Authorization", "Bearer " + token))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value(
                            "Authentication is required or the access token is invalid."));
        } finally {
            deleteAccount(account);
        }
    }

    @Test
    void unauthenticatedBusinessApisReturnJsonUnauthorized() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        mockMvc.perform(get("/api/rooms"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        mockMvc.perform(get("/api/bookings/{id}", 987654321L))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/equipment/{equipmentId}/allocations", 100L))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/labs/{labId}/equipment", 106L))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void staticFrontendResourcesAreAvailableWithoutAuthentication() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        mockMvc.perform(get("/"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/style.css"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/script.js"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/room-type-utils.js"))
                .andExpect(status().isOk());
    }

    @Test
    void validStudentTokenAllowsOnlyStudentReadableApis()
            throws Exception {
        UserAccountEntity account = newAccount(uniqueEmail(), true);
        userAccountRepository.saveAndFlush(account);
        String token = issueToken(
                account.getId(),
                account.getRole(),
                Instant.now(),
                Instant.now().plusSeconds(900),
                jwtProperties.getIssuer(),
                jwtProperties.getAudience());
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        try {
            mockMvc.perform(get("/api/rooms").header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/bookings/{id}", 987654321L)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Access is denied."));
            Long seededLabId = roomRepository.findByRoomNo(106).orElseThrow().getId();
            mockMvc.perform(get("/api/labs/{labId}/equipment", seededLabId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Access is denied."));
        } finally {
            deleteAccount(account);
        }
    }

    @Test
    void expiredTamperedWrongIssuerAndWrongAudienceTokensAreRejected() throws Exception {
        UserAccountEntity account = newAccount(uniqueEmail(), true);
        userAccountRepository.saveAndFlush(account);
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        try {
            assertUnauthorized(mockMvc, "not-a-jwt");
            String expired = issueToken(
                    account.getId(),
                    account.getRole(),
                    Instant.now().minusSeconds(300),
                    Instant.now().minusSeconds(120),
                    jwtProperties.getIssuer(),
                    jwtProperties.getAudience());
            assertUnauthorized(mockMvc, expired);

            String valid = issueToken(
                    account.getId(),
                    account.getRole(),
                    Instant.now(),
                    Instant.now().plusSeconds(900),
                    jwtProperties.getIssuer(),
                    jwtProperties.getAudience());
            assertUnauthorized(mockMvc, tamperSignature(valid));

            String wrongIssuer = issueToken(
                    account.getId(),
                    account.getRole(),
                    Instant.now(),
                    Instant.now().plusSeconds(900),
                    "https://untrusted.example",
                    jwtProperties.getAudience());
            assertUnauthorized(mockMvc, wrongIssuer);

            String wrongAudience = issueToken(
                    account.getId(),
                    account.getRole(),
                    Instant.now(),
                    Instant.now().plusSeconds(900),
                    jwtProperties.getIssuer(),
                    "another-api");
            assertUnauthorized(mockMvc, wrongAudience);
        } finally {
            deleteAccount(account);
        }
    }

    private UserAccountEntity newAccount(String email, boolean enabled) {
        UserAccountEntity account = new UserAccountEntity();
        account.setEmail(email);
        account.setDisplayName("Authentication Integration Test");
        account.setPasswordHash(passwordEncoder.encode(TEST_PASSWORD));
        account.setRole(UserRole.STUDENT);
        account.setEnabled(enabled);
        return account;
    }

    private String issueToken(
            Long accountId,
            UserRole role,
            Instant issuedAt,
            Instant expiresAt,
            String issuer,
            String audience) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(accountId.toString())
                .audience(List.of(audience))
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim("role", role.name())
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(RS256).keyId("ephemeral-test-rsa").build(),
                claims)).getTokenValue();
    }

    private void assertInvalidLogin(MockMvc mockMvc, String email, String password)
            throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, password)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password."));
    }

    private void assertUnauthorized(MockMvc mockMvc, String token) throws Exception {
        mockMvc.perform(get("/api/rooms").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    private String tamperSignature(String token) {
        int separator = token.lastIndexOf('.');
        String signature = token.substring(separator + 1);
        char replacement = signature.charAt(0) == 'A' ? 'B' : 'A';
        return token.substring(0, separator + 1) + replacement + signature.substring(1);
    }

    private void deleteAccount(UserAccountEntity account) {
        if (account.getId() != null) {
            userAccountRepository.deleteById(account.getId());
        }
    }

    private static String uniqueEmail() {
        return "auth-" + UUID.randomUUID() + "@example.test";
    }

    private static String loginJson(String email, String password) {
        return """
                {"email":"%s","password":"%s"}
                """.formatted(email, password);
    }
}
