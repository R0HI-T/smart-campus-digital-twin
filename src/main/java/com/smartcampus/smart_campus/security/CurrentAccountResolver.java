package com.smartcampus.smart_campus.security;

import com.smartcampus.smart_campus.entity.UserAccountEntity;
import com.smartcampus.smart_campus.entity.UserAccountRepository;
import java.util.Objects;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class CurrentAccountResolver {

    private final UserAccountRepository userAccountRepository;

    public CurrentAccountResolver(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public UserAccountEntity requireCurrentAccount() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)
                || !authentication.isAuthenticated()) {
            throw new AuthenticationCredentialsNotFoundException(
                    "A valid JWT authentication is required.");
        }

        String accountIdClaim = jwtAuthentication.getToken().getSubject();
        if (!Objects.equals(accountIdClaim, jwtAuthentication.getName())) {
            throw new BadCredentialsException("Invalid access token.");
        }

        long accountId;
        try {
            accountId = Long.parseLong(accountIdClaim);
        } catch (NumberFormatException exception) {
            throw new BadCredentialsException("Invalid access token.", exception);
        }

        return userAccountRepository.findById(accountId)
                .filter(UserAccountEntity::isEnabled)
                .orElseThrow(() -> new BadCredentialsException("Invalid access token."));
    }
}
