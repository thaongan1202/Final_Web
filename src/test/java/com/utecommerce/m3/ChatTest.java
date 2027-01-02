package com.utecommerce.m3;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.chat.AiChatMessage;
import com.utecommerce.dto.chat.ChatMessageDTO;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.PaymentMethod;
import com.utecommerce.entity.Promotion;
import com.utecommerce.repository.ChatConversationRepository;
import com.utecommerce.repository.ChatMessageRepository;
import com.utecommerce.service.AiChatClient;
import com.utecommerce.service.AiChatService;
import com.utecommerce.service.SupportChatService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatTest extends M3TestSupport {

    @Autowired SupportChatService supportChat;
    @Autowired AiChatService aiChat;
    @Autowired ChatConversationRepository conversationRepository;
    @Autowired ChatMessageRepository messageRepository;
    @Autowired WebApplicationContext context;
    @MockitoBean AiChatClient aiClient;
    @MockitoBean SimpMessagingTemplate messagingTemplate;

    MockMvc mvc;

    @BeforeEach
    void setUpMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @AfterEach
    void cleanChat() {
        messageRepository.deleteAll();
        conversationRepository.deleteAll();
    }

    // ----- Chat với nhân viên -----

    @Test
    @DisplayName("Khách nhắn, nhân viên trả lời: lưu đúng thứ tự, đếm chưa đọc và đẩy realtime cho hai phía")
    void customerAndStaffExchangeMessages() {
        ChatMessageDTO first = supportChat.sendFromCustomer(customer, "  Shop còn size M không?  ");
        assertThat(first.content()).isEqualTo("Shop còn size M không?");
        assertThat(supportChat.countUnreadForStaff()).isEqualTo(1);

        supportChat.markReadByStaff(first.conversationId());
        supportChat.replyFromStaff(first.conversationId(), admin, "Còn bạn nhé");

        assertThat(supportChat.countUnreadForStaff()).isZero();
        assertThat(supportChat.countUnreadForCustomer(customer.getId())).isEqualTo(1);
        assertThat(supportChat.getCustomerMessages(customer.getId(), 0)).extracting(ChatMessageDTO::content)
                .containsExactly("Shop còn size M không?", "Còn bạn nhé");
        assertThat(supportChat.getCustomerMessages(customer.getId(), first.id())).hasSize(1);
        supportChat.markReadByCustomer(customer.getId());
        assertThat(supportChat.countUnreadForCustomer(customer.getId())).isZero();

        verify(messagingTemplate).convertAndSend("/topic/admin/chat", first);
        verify(messagingTemplate).convertAndSendToUser(customer.getEmail(), "/queue/chat", first);
    }

    @Test
    @DisplayName("Mỗi khách một cuộc trò chuyện, không thấy tin của khách khác; hộp thư xếp tin mới lên đầu")
    void conversationsAreIsolated() {
        supportChat.sendFromCustomer(customer, "Tin của A");
        supportChat.sendFromCustomer(otherCustomer, "Tin của B");
        supportChat.sendFromCustomer(customer, "Tin thứ hai của A");

        assertThat(supportChat.getCustomerMessages(otherCustomer.getId(), 0)).extracting(ChatMessageDTO::content)
                .containsExactly("Tin của B");
        var inbox = supportChat.getInbox(PageRequest.of(0, 10)).getContent();
        assertThat(inbox).hasSize(2);
        assertThat(inbox.get(0).customerEmail()).isEqualTo(customer.getEmail());
        assertThat(inbox.get(0).unreadCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("Chặn gửi dồn dập và chặn nhân viên nhắn vào vai khách")
    void limitsSpam() {
        for (int i = 0; i < 15; i++) {
            supportChat.sendFromCustomer(customer, "tin " + i);
        }
        assertThatThrownBy(() -> supportChat.sendFromCustomer(customer, "thêm")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> supportChat.sendFromCustomer(admin, "x")).isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("API: phải đăng nhập, khách không vào được API nhân viên, kiểm tra CSRF và tin trống")
    void supportApiSecurity() throws Exception {
        String body = "{\"content\":\"Xin chào\"}";
        mvc.perform(post("/api/v1/chat/support/messages").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/chat/support/messages").with(user(customer.getEmail()))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/chat/support/messages").with(user(customer.getEmail())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"   \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/chat/support/messages").with(user(customer.getEmail())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.fromStaff").value(false));

        mvc.perform(get("/api/v1/admin/chat/conversations").with(user(customer.getEmail()).roles("USER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/chat/conversations").with(user(admin.getEmail()).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].unreadCount").value(1));
    }

    @Test
    @DisplayName("Giao diện: khách thấy khung chat hai tab, nhân viên thấy lối vào trang trả lời")
    void widgetIsRendered() throws Exception {
        mvc.perform(get("/products")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("id=\"chatPaneAi\""),
                        org.hamcrest.Matchers.containsString("id=\"chatPaneStaff\""))));
        mvc.perform(get("/admin/chat").with(user(admin.getEmail()).roles("ADMIN"))).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("id=\"chatInbox\""),
                        org.hamcrest.Matchers.containsString("id=\"chatStaffLink\""),
                        org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("id=\"chatWidget\"")))));
        mvc.perform(get("/admin/chat").with(user(customer.getEmail()).roles("USER"))).andExpect(status().isForbidden());
    }

    // ----- Trợ lý AI -----

    @Test
    @DisplayName("Không có khóa Claude: trả lời từ dữ liệu shop, tìm theo tên, màu và mức giá")
    void builtInAnswers() {
        newVoucher("CHATBOT10", null, Promotion.DiscountType.PERCENTAGE, 10, null, null);
        assertThat(ask("có áo " + uid + " màu đen dưới 60k không", null).products())
                .extracting(AiChatMessage.ProductCard::slug).startsWith("ao-b-" + uid).doesNotContain("ao-a-" + uid);
        assertThat(ask("áo " + uid + " từ 80k đến 120k", null).products())
                .extracting(AiChatMessage.ProductCard::slug).startsWith("ao-a-" + uid).doesNotContain("ao-b-" + uid);
        assertThat(ask("Voucher đang có", null).content()).contains("CHATBOT10: giảm 10%");
        assertThat(ask("Phí ship bao nhiêu?", null).content()).contains("GHN " + uid + ": 20.000đ");
        assertThat(ask("Chính sách đổi trả", null).content()).contains("7 ngày");
        assertThat(ask("thời tiết hôm nay thế nào", null).products()).isEmpty();
        assertThat(ask("cho mình gặp nhân viên", null).content()).contains("Nhân viên");
    }

    @Test
    @DisplayName("Hỏi đơn hàng: chỉ thấy đơn của chính mình, khách vãng lai được mời đăng nhập")
    void ordersArePrivate() {
        Order order = placeOrderA(1, PaymentMethod.COD);
        assertThat(ask("kiểm tra đơn hàng của tôi", customer.getId()).content()).contains(order.getOrderCode());
        assertThat(ask("kiểm tra đơn hàng của tôi", otherCustomer.getId()).content()).doesNotContain(order.getOrderCode());
        assertThat(ask("kiểm tra đơn hàng của tôi", null).content()).contains("đăng nhập");
    }

    @Test
    @DisplayName("Có Claude: gửi kèm dữ liệu thật, đổi thẻ thành sản phẩm và bỏ sản phẩm bịa")
    void claudeAnswerIsGrounded() {
        when(aiClient.isConfigured()).thenReturn(true);
        when(aiClient.complete(anyString(), any(), anyString())).thenReturn(Optional.of(
                "Bạn xem Áo A nhé [SP:ao-a-" + uid + "] hoặc [SP:khong-co-that]."));
        AiChatMessage answer = ask("áo " + uid, null);
        assertThat(answer.content()).startsWith("Bạn xem Áo A nhé").doesNotContain("[SP:");
        assertThat(answer.products()).extracting(AiChatMessage.ProductCard::slug).containsExactly("ao-a-" + uid);

        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(aiClient).complete(anyString(), eq(List.of()), prompt.capture());
        assertThat(prompt.getValue()).contains("slug=ao-a-" + uid, "100.000đ", "GHN " + uid)
                .doesNotContain("Đơn gần đây");
    }

    @Test
    @DisplayName("Claude lỗi hoặc hết lượt: tự chuyển sang câu trả lời nội bộ")
    void fallsBackWhenClaudeFails() {
        when(aiClient.isConfigured()).thenReturn(true);
        when(aiClient.complete(anyString(), any(), anyString())).thenReturn(Optional.empty());
        assertThat(ask("Chính sách đổi trả", null).content()).contains("7 ngày");
    }

    @Test
    @DisplayName("API AI: khách vãng lai dùng được, nhớ hội thoại trong phiên và giới hạn 10 câu mỗi phút")
    void aiApiKeepsSessionHistory() throws Exception {
        MockHttpSession session = new MockHttpSession();
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/v1/chat/ai").session(session).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"xin chào\"}")).andExpect(status().isOk());
        }
        mvc.perform(get("/api/v1/chat/ai").session(session)).andExpect(jsonPath("$.data.length()").value(12));
        mvc.perform(post("/api/v1/chat/ai").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"xin chào\"}"))
                .andExpect(status().isTooManyRequests());
    }

    private AiChatMessage ask(String question, Long userId) {
        return aiChat.answer(List.of(), question, userId);
    }
}
