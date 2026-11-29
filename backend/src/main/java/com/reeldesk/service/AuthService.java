package com.reeldesk.service;

import com.reeldesk.domain.AppUser;
import com.reeldesk.domain.Role;
import com.reeldesk.repo.AppUserRepository;
import com.reeldesk.security.JwtService;
import com.reeldesk.web.dto.AuthDtos.AuthResponse;
import com.reeldesk.web.dto.AuthDtos.LoginRequest;
import com.reeldesk.web.dto.AuthDtos.RegisterRequest;
import com.reeldesk.web.dto.AuthDtos.UserView;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Locale;

@Service
public class AuthService {

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final Clock clock;

    public AuthService(AppUserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService, Clock clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.clock = clock;
    }

    /** Self sign-up always creates a VIEWER; staff accounts are created by an admin. */
    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("An account with this email already exists");
        }
        AppUser user = users.save(new AppUser(email, passwordEncoder.encode(req.password()),
                req.displayName().trim(), Role.VIEWER, clock.instant()));
        return tokenFor(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        AppUser user = users.findByEmailIgnoreCase(req.email().trim())
                .filter(u -> passwordEncoder.matches(req.password(), u.getPasswordHash()))
                // Same message for unknown email and wrong password, so accounts cannot be enumerated.
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));
        return tokenFor(user);
    }

    @Transactional(readOnly = true)
    public UserView me(Long userId) {
        return users.findById(userId).map(Mappers::user)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    private AuthResponse tokenFor(AppUser user) {
        JwtService.IssuedToken issued = jwtService.issue(user);
        return new AuthResponse(issued.token(), issued.expiresAt(), Mappers.user(user));
    }
}
