package com.smartcampus.smart_campus.security;

import com.smartcampus.smart_campus.entity.UserAccountEntity;
import com.smartcampus.smart_campus.entity.UserAccountRepository;
import com.smartcampus.smart_campus.entity.UserRole;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class DatabaseUserDetailsService implements UserDetailsService {

    private final UserAccountRepository userAccountRepository;

    public DatabaseUserDetailsService(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        String normalizedEmail = UserAccountEntity.normalizeEmail(username);
        UserAccountEntity account = userAccountRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new UsernameNotFoundException("Invalid email or password."));
        UserRole role = account.getRole();

        return User.withUsername(account.getEmail())
                .password(account.getPasswordHash())
                .authorities("ROLE_" + role.name())
                .disabled(!account.isEnabled())
                .build();
    }
}
