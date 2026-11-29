package com.reeldesk.web;

import com.reeldesk.security.JwtPrincipal;
import com.reeldesk.service.AuthService;
import com.reeldesk.web.dto.AuthDtos.AuthResponse;
import com.reeldesk.web.dto.AuthDtos.LoginRequest;
import com.reeldesk.web.dto.AuthDtos.RegisterRequest;
import com.reeldesk.web.dto.AuthDtos.UserView;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/api/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest req) {
        return authService.register(req);
    }

    @PostMapping("/api/auth/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        return authService.login(req);
    }

    @GetMapping("/api/me")
    public UserView me(@AuthenticationPrincipal JwtPrincipal principal) {
        return authService.me(principal.userId());
    }
}
