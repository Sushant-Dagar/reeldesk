package com.reeldesk.security;

import com.reeldesk.domain.Role;

public record JwtPrincipal(Long userId, String email, Role role) {
}
