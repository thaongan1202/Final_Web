package com.utecommerce.controller;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.returns.CreateReturnRequest;
import com.utecommerce.service.ReturnService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/account/returns")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class ReturnController {

    private final ReturnService returnService;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping({"", "/new"})
    public String myReturns(
            @RequestParam(value = "orderId", required = false) Long selectedOrderId,
            Model model) {
        Long userId = currentUserHelper.requireCurrentUserId();
        if (!model.containsAttribute("returnForm")) {
            CreateReturnRequest form = new CreateReturnRequest();
            form.setOrderId(selectedOrderId);
            model.addAttribute("returnForm", form);
        }
        model.addAttribute("selectedOrderId", selectedOrderId);
        model.addAttribute("myReturns", returnService.getMyReturns(userId));
        model.addAttribute("eligibleOrders", returnService.getEligibleOrdersForReturn(userId));
        model.addAttribute("returnWindowDays", returnService.getReturnWindowDays());
        model.addAttribute("pageTitle", "Yêu cầu đổi trả - UTECommerce");
        return "account/returns";
    }

    @PostMapping
    public String createReturn(
            @Valid @ModelAttribute("returnForm") CreateReturnRequest returnForm,
            BindingResult bindingResult,
            @RequestParam(value = "evidenceFiles", required = false) List<MultipartFile> evidenceFiles,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            String msg = bindingResult.getFieldError() != null
                    ? bindingResult.getFieldError().getDefaultMessage()
                    : "Thông tin yêu cầu đổi trả không hợp lệ.";
            redirectAttributes.addFlashAttribute("errorMessage", msg);
            return "redirect:/account/returns" + (returnForm.getOrderId() != null ? "?orderId=" + returnForm.getOrderId() : "");
        }

        try {
            Long userId = currentUserHelper.requireCurrentUserId();
            returnService.createReturn(userId, returnForm.getOrderId(), returnForm.getReason(), evidenceFiles);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã gửi yêu cầu đổi trả thành công! Quản trị viên sẽ xem xét và phản hồi sớm nhất.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/account/returns" + (returnForm.getOrderId() != null ? "?orderId=" + returnForm.getOrderId() : "");
        }

        return "redirect:/account/returns";
    }
}
