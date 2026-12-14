package com.smartcampus.smart_campus;

import com.smartcampus.smart_campus.dto.LoginRequest;
import com.smartcampus.smart_campus.dto.LoginResponse;
import com.smartcampus.smart_campus.entity.UserAccountEntity;
import com.smartcampus.smart_campus.entity.UserAccountRepository;
import com.smartcampus.smart_campus.security.JwtProperties;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    static final String UNKNOWN_ACCOUNT_PASSWORD_HASH =
            "$2a$12$woKugI1DNa85MQKK38s/5udmJgai/rIUHCbBax73A1vS2AaRkuxIm";

    private final AuthenticationManager authenticationManager;
    private final UserAccountRepository userAccountRepository;
    private final JwtEncoder jwtEncoder;
    private final JwtProperties jwtProperties;
    private final PasswordEncoder passwordEncoder;

    public AuthService(
            AuthenticationManager authenticationManager,
            UserAccountRepository userAccountRepository,
            JwtEncoder jwtEncoder,
            JwtProperties jwtProperties,
            PasswordEncoder passwordEncoder) {
        this.authenticationManager = authenticationManager;
        this.userAccountRepository = userAccountRepository;
        this.jwtEncoder = jwtEncoder;
        this.jwtProperties = jwtProperties;
        this.passwordEncoder = passwordEncoder;
    }

    public LoginResponse login(LoginRequest request) {
        String normalizedEmail = UserAccountEntity.normalizeEmail(request.email());
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BadCredentialsException("Invalid email or password.");
        }
        if (userAccountRepository.findByEmail(normalizedEmail).isEmpty()) {
            passwordEncoder.matches(request.password(), UNKNOWN_ACCOUNT_PASSWORD_HASH);
            throw new BadCredentialsException("Invalid email or password.");
        }
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.password()));

        UserAccountEntity account = userAccountRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new IllegalStateException(
                        "Authenticated user account was not found."));
        Instant issuedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = issuedAt.plusSeconds(jwtProperties.getAccessTokenSeconds());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(jwtProperties.getIssuer())
                .subject(account.getId().toString())
                .audience(List.of(jwtProperties.getAudience()))
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim("role", account.getRole().name())
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256)
                .keyId(jwtProperties.getKeyId())
                .build();
        String accessToken = jwtEncoder.encode(
                JwtEncoderParameters.from(header, claims)).getTokenValue();

        return new LoginResponse(
                accessToken,
                "Bearer",
                jwtProperties.getAccessTokenSeconds(),
                expiresAt);
    }
}
