package com.utecommerce.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

import java.security.Principal;

/**
 * Enforces principal-based STOMP destination authorization (Section 05.5, T-WS-01, M4-T07, M4-T08):
 * - /topic/admin/** requires ROLE_ADMIN
 * - /user/** requires authentication and forbids subscribing to another user's destination
 * - /queue/** requires authentication
 * - Clients cannot SEND directly into /topic/** or /queue/**
 */
@Component
@Slf4j
public class StompAuthorizationInterceptor implements ChannelInterceptor {

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        String destination = accessor.getDestination();
        Principal user = accessor.getUser();

        if (command == StompCommand.SUBSCRIBE) {
            authorizeSubscription(destination, user);
        } else if (command == StompCommand.SEND) {
            authorizeSend(destination, user);
        }

        return message;
    }

    private void authorizeSubscription(String destination, Principal user) {
        if (destination == null || destination.isBlank()) {
            throw new AccessDeniedException("STOMP destination không hợp lệ.");
        }

        if (destination.startsWith("/topic/admin")) {
            if (!hasAdminRole(user)) {
                log.warn("Denied non-admin STOMP subscription to {} by principal={}",
                        destination, user != null ? user.getName() : "anonymous");
                throw new AccessDeniedException("Chỉ quản trị viên (ROLE_ADMIN) mới có quyền đăng ký kênh này.");
            }
            return;
        }

        if (destination.startsWith("/user/")) {
            if (!isAuthenticated(user)) {
                log.warn("Denied unauthenticated STOMP subscription to {}", destination);
                throw new AccessDeniedException("Vui lòng đăng nhập để nhận thông báo cá nhân.");
            }
            // /user/queue/... is automatically resolved to the connected user's own session by Spring.
            // Any explicit /user/{username}/... MUST match the authenticated user's name.
            String remainder = destination.substring("/user/".length());
            if (!remainder.startsWith("queue/") && !remainder.startsWith("topic/")) {
                int slashIndex = remainder.indexOf('/');
                String targetUsername = slashIndex > 0 ? remainder.substring(0, slashIndex) : remainder;
                if (!targetUsername.equals(user.getName())) {
                    log.warn("Denied cross-user STOMP subscription to {} by principal={}",
                            destination, user.getName());
                    throw new AccessDeniedException("Không được phép đăng ký kênh thông báo của người dùng khác.");
                }
            }
            return;
        }

        if (destination.startsWith("/queue/")) {
            if (!isAuthenticated(user)) {
                throw new AccessDeniedException("Vui lòng đăng nhập để đăng ký hàng đợi thông báo.");
            }
        }
    }

    private void authorizeSend(String destination, Principal user) {
        if (destination == null || destination.isBlank()) {
            throw new AccessDeniedException("STOMP destination không hợp lệ.");
        }
        if (destination.startsWith("/topic/") || destination.startsWith("/queue/")) {
            log.warn("Blocked direct client SEND to broker destination {} by principal={}",
                    destination, user != null ? user.getName() : "anonymous");
            throw new AccessDeniedException("Client không được phép gửi trực tiếp vào broker topic/queue.");
        }
        if (destination.startsWith("/app/") && !isAuthenticated(user)) {
            throw new AccessDeniedException("Vui lòng đăng nhập để gửi lệnh WebSocket.");
        }
    }

    private boolean isAuthenticated(Principal principal) {
        if (principal instanceof Authentication auth) {
            return auth.isAuthenticated()
                    && !"anonymousUser".equalsIgnoreCase(String.valueOf(auth.getPrincipal()));
        }
        return principal != null && principal.getName() != null && !principal.getName().isBlank();
    }

    private boolean hasAdminRole(Principal principal) {
        if (!(principal instanceof Authentication auth) || !isAuthenticated(principal)) {
            return false;
        }
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(role -> "ROLE_ADMIN".equals(role) || "ROLE_MANAGER".equals(role));
    }
}
