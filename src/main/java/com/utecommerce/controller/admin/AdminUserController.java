package com.utecommerce.controller.admin;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.User;
import com.utecommerce.service.AdminMarketplaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/users")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminMarketplaceService marketplaceService;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping
    public String listUsers(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size,
            Model model) {
        Page<User> userPage = marketplaceService.searchUsers(
                keyword, role, active,
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 50)),
                        Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))));

        model.addAttribute("userPage", userPage);
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedRole", role);
        model.addAttribute("selectedActive", active);
        model.addAttribute("roles", Role.values());
        model.addAttribute("pageTitle", "Quản lý Người dùng - UTECommerce Admin");
        return "admin/users/index";
    }

    @PostMapping("/{userId}/toggle-active")
    public String toggleActive(@PathVariable Long userId, RedirectAttributes redirectAttributes) {
        try {
            Long actorId = currentUserHelper.requireCurrentUserId();
            User updated = marketplaceService.toggleUserActive(userId, actorId);
            String state = Boolean.TRUE.equals(updated.getActive()) ? "mở khóa" : "tạm khóa";
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã " + state + " tài khoản " + updated.getEmail() + ".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/{userId}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public String changeRole(
            @PathVariable Long userId,
            @RequestParam Role role,
            RedirectAttributes redirectAttributes) {
        try {
            Long actorId = currentUserHelper.requireCurrentUserId();
            User updated = marketplaceService.changeUserRole(userId, role, actorId);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã cập nhật vai trò của " + updated.getEmail() + " thành " + role + ".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users";
    }
}
