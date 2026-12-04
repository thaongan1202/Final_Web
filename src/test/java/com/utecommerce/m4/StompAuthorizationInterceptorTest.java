package com.utecommerce.m4;

import com.utecommerce.config.StompAuthorizationInterceptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.security.Principal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class StompAuthorizationInterceptorTest {

    private StompAuthorizationInterceptor interceptor;
    private MessageChannel channel;
    private Principal customerAlice;
    private Principal adminPrincipal;

    @BeforeEach
    void setUp() {
        interceptor = new StompAuthorizationInterceptor();
        channel = mock(MessageChannel.class);
        customerAlice = new UsernamePasswordAuthenticationToken(
                "alice@utecommerce.com", "N/A", List.of(new SimpleGrantedAuthority("ROLE_USER")));
        adminPrincipal = new UsernamePasswordAuthenticationToken(
                "admin@utecommerce.com", "N/A", List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    @Test
    @DisplayName("M4-T07 / T-WS-01: User can subscribe only to own notification queue, not another user's")
    void userSubscribesOwnNotificationOnly() {
        Message<byte[]> ownImplicit = buildFrame(StompCommand.SUBSCRIBE, "/user/queue/notifications", customerAlice);
        assertThat(interceptor.preSend(ownImplicit, channel)).isNotNull();

        Message<byte[]> ownExplicit = buildFrame(
                StompCommand.SUBSCRIBE, "/user/alice@utecommerce.com/queue/notifications", customerAlice);
        assertThat(interceptor.preSend(ownExplicit, channel)).isNotNull();

        Message<byte[]> otherUserQueue = buildFrame(
                StompCommand.SUBSCRIBE, "/user/bob@utecommerce.com/queue/notifications", customerAlice);
        assertThatThrownBy(() -> interceptor.preSend(otherUserQueue, channel))
                .isInstanceOf(AccessDeniedException.class);

        Message<byte[]> anonymousQueue = buildFrame(StompCommand.SUBSCRIBE, "/user/queue/notifications", null);
        assertThatThrownBy(() -> interceptor.preSend(anonymousQueue, channel))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("M4-T08 / T-WS-01: Customer subscription to Admin topic is rejected; Admin is allowed")
    void customerSubscriptionToAdminDestinationRejected() {
        Message<byte[]> customerToAdmin = buildFrame(
                StompCommand.SUBSCRIBE, "/topic/admin/notifications", customerAlice);
        assertThatThrownBy(() -> interceptor.preSend(customerToAdmin, channel))
                .isInstanceOf(AccessDeniedException.class);

        Message<byte[]> anonToAdmin = buildFrame(
                StompCommand.SUBSCRIBE, "/topic/admin/notifications", null);
        assertThatThrownBy(() -> interceptor.preSend(anonToAdmin, channel))
                .isInstanceOf(AccessDeniedException.class);

        Message<byte[]> adminToAdmin = buildFrame(
                StompCommand.SUBSCRIBE, "/topic/admin/notifications", adminPrincipal);
        assertThat(interceptor.preSend(adminToAdmin, channel)).isNotNull();
    }

    @Test
    @DisplayName("Direct client SEND to broker topic/queue is blocked")
    void directClientSendToBrokerRejected() {
        Message<byte[]> spoofSend = buildFrame(StompCommand.SEND, "/topic/admin/notifications", customerAlice);
        assertThatThrownBy(() -> interceptor.preSend(spoofSend, channel))
                .isInstanceOf(AccessDeniedException.class);
    }

    private Message<byte[]> buildFrame(StompCommand command, String destination, Principal principal) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setDestination(destination);
        accessor.setUser(principal);
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
