package com.utecommerce.controller.admin;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
public class AdminChatController {

    @GetMapping("/admin/chat")
    public String inbox(Model model) {
        model.addAttribute("pageTitle", "Chat khách hàng - Admin");
        return "admin/chat/index";
    }
}
