package com.smartcampus.smart_campus.security;

import com.smartcampus.smart_campus.entity.UserAccountEntity;
import com.smartcampus.smart_campus.entity.UserAccountRepository;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class DatabaseJwtAuthenticationConverter
        implements Converter<Jwt, JwtAuthenticationToken> {

    private final UserAccountRepository userAccountRepository;

    public DatabaseJwtAuthenticationConverter(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @Override
    public JwtAuthenticationToken convert(Jwt jwt) {
        Long accountId;
        try {
            accountId = Long.valueOf(jwt.getSubject());
        } catch (NumberFormatException exception) {
            throw new BadCredentialsException("Invalid access token.");
        }

        UserAccountEntity account = userAccountRepository.findById(accountId)
                .filter(UserAccountEntity::isEnabled)
                .orElseThrow(() -> new BadCredentialsException("Invalid access token."));
        String tokenRole = jwt.getClaimAsString("role");
        if (tokenRole == null || !tokenRole.equals(account.getRole().name())) {
            throw new BadCredentialsException("Invalid access token.");
        }

        List<GrantedAuthority> authorities =
                List.of(new SimpleGrantedAuthority("ROLE_" + account.getRole().name()));
        return new JwtAuthenticationToken(jwt, authorities, account.getId().toString());
    }
}
