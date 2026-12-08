package com.utecommerce.common;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.entity.User;
import com.utecommerce.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Resolves the authenticated User strictly from Spring Security's verified Principal.
 * Never trusts client-provided userId fields.
 */
@Component
@RequiredArgsConstructor
public class CurrentUserHelper {

    private final UserRepository userRepository;

    public Optional<User> getCurrentUserOptional() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()
                || "anonymousUser".equalsIgnoreCase(String.valueOf(auth.getPrincipal()))) {
            return Optional.empty();
        }
        return userRepository.findByEmail(auth.getName());
    }

    public Optional<Long> getCurrentUserIdOptional() {
        return getCurrentUserOptional().map(User::getId);
    }

    public User requireCurrentUser() {
        return getCurrentUserOptional()
                .orElseThrow(() -> BusinessException.forbidden("Vui lòng đăng nhập để thực hiện thao tác này."));
    }

    public Long requireCurrentUserId() {
        return requireCurrentUser().getId();
    }
}
