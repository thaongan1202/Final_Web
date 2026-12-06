package com.utecommerce.controller.admin;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.entity.Store;
import com.utecommerce.entity.StoreStatus;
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
@RequestMapping("/admin/stores")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminStoreController {

    private final AdminMarketplaceService marketplaceService;

    @GetMapping
    public String listStores(
            @RequestParam(required = false) StoreStatus status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size,
            Model model) {
        Page<Store> storePage = marketplaceService.searchStores(
                status, keyword,
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 50)),
                        Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))));

        model.addAttribute("storePage", storePage);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("keyword", keyword);
        model.addAttribute("statuses", StoreStatus.values());
        model.addAttribute("commissions", marketplaceService.getActiveCommissions());
        model.addAttribute("pageTitle", "Quản lý Cửa hàng (Shops) - Admin");
        return "admin/stores/index";
    }

    @PostMapping("/{storeId}/approve")
    public String approveStore(
            @PathVariable Long storeId,
            @RequestParam(required = false) Long commissionId,
            @RequestParam(required = false) String adminNote,
            RedirectAttributes redirectAttributes) {
        try {
            Store approved = marketplaceService.approveStore(storeId, commissionId, adminNote);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã duyệt mở cửa hàng \"" + approved.getName() + "\" và cấp quyền Vendor cho chủ shop!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/stores";
    }

    @PostMapping("/{storeId}/status")
    public String updateStatus(
            @PathVariable Long storeId,
            @RequestParam StoreStatus status,
            @RequestParam(required = false) String adminNote,
            RedirectAttributes redirectAttributes) {
        try {
            Store updated = marketplaceService.updateStoreStatus(storeId, status, adminNote);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã cập nhật trạng thái cửa hàng \"" + updated.getName() + "\" sang " + status + ".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/stores";
    }

    @PostMapping("/{storeId}/commission")
    public String assignCommission(
            @PathVariable Long storeId,
            @RequestParam Long commissionId,
            RedirectAttributes redirectAttributes) {
        try {
            Store updated = marketplaceService.assignStoreCommission(storeId, commissionId);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã gán mức chiết khấu mới cho cửa hàng \"" + updated.getName() + "\".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/stores";
    }
}
