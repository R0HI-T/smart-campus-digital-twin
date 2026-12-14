package com.smartcampus.smart_campus;

import static org.springframework.security.oauth2.jose.jws.SignatureAlgorithm.RS256;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.smartcampus.smart_campus.entity.UserAccountEntity;
import com.smartcampus.smart_campus.entity.UserAccountRepository;
import com.smartcampus.smart_campus.entity.UserRole;
import com.smartcampus.smart_campus.security.JwtProperties;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

final class AuthenticatedMockMvc {

    private static final Map<WebApplicationContext, Long> TEST_ACCOUNT_IDS = new WeakHashMap<>();

    private AuthenticatedMockMvc() {
    }

    static synchronized MockMvc build(WebApplicationContext context) {
        cleanup(context);

        UserAccountRepository userAccountRepository =
                context.getBean(UserAccountRepository.class);
        UserAccountEntity account = new UserAccountEntity();
        account.setEmail("authenticated-mock-" + UUID.randomUUID() + "@example.test");
        account.setDisplayName("Authenticated Integration Admin");
        account.setPasswordHash(context.getBean(PasswordEncoder.class).encode("test-only-password"));
        account.setRole(UserRole.ADMIN);
        account.setEnabled(true);
        account = userAccountRepository.saveAndFlush(account);
        TEST_ACCOUNT_IDS.put(context, account.getId());

        JwtProperties properties = context.getBean(JwtProperties.class);
        Instant issuedAt = Instant.now();
        String token = context.getBean(JwtEncoder.class).encode(JwtEncoderParameters.from(
                JwsHeader.with(RS256).keyId(properties.getKeyId()).build(),
                JwtClaimsSet.builder()
                        .issuer(properties.getIssuer())
                        .subject(account.getId().toString())
                        .audience(List.of(properties.getAudience()))
                        .issuedAt(issuedAt)
                        .expiresAt(issuedAt.plusSeconds(900))
                        .claim("role", account.getRole().name())
                        .build())).getTokenValue();

        return MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .defaultRequest(get("/").header("Authorization", "Bearer " + token))
                .build();
    }

    static synchronized void cleanup(WebApplicationContext context) {
        Long accountId = TEST_ACCOUNT_IDS.remove(context);
        if (accountId == null) {
            return;
        }

        JdbcTemplate jdbcTemplate = context.getBean(JdbcTemplate.class);
        jdbcTemplate.update("DELETE FROM room_booking WHERE user_id = ?", accountId);
        jdbcTemplate.update("DELETE FROM user_account WHERE id = ?", accountId);
    }
}
