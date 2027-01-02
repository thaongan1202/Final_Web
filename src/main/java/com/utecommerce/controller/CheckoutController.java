package com.utecommerce.controller;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.cart.CartDTO;
import com.utecommerce.dto.cart.CartStoreGroupDTO;
import com.utecommerce.dto.order.CheckoutRequest;
import com.utecommerce.entity.Address;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.PaymentMethod;
import com.utecommerce.entity.ShippingCarrier;
import com.utecommerce.entity.Store;
import com.utecommerce.entity.User;
import com.utecommerce.repository.AddressRepository;
import com.utecommerce.repository.ShippingCarrierRepository;
import com.utecommerce.repository.StoreRepository;
import com.utecommerce.service.CartService;
import com.utecommerce.service.CheckoutPricingService;
import com.utecommerce.service.OrderService;
import com.utecommerce.service.PaymentService;
import com.utecommerce.service.PromotionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/checkout")
@RequiredArgsConstructor
public class CheckoutController {

    private final CartService cartService;
    private final CheckoutPricingService pricingService;
    private final OrderService orderService;
    private final PaymentService paymentService;
    private final PromotionService promotionService;
    private final AddressRepository addressRepository;
    private final ShippingCarrierRepository carrierRepository;
    private final StoreRepository storeRepository;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping
    public String checkout(Model model, RedirectAttributes redirectAttributes) {
        User user = currentUserHelper.requireCurrentUser();
        if (!model.containsAttribute("checkoutForm")) {
            model.addAttribute("checkoutForm", defaultForm(user));
        }
        return render(user, (CheckoutRequest) model.getAttribute("checkoutForm"), model, redirectAttributes);
    }

    /** Tính lại tiền khi khách đổi nhà vận chuyển hoặc bấm Áp dụng voucher; chưa kiểm tra thông tin nhận hàng. */
    @PostMapping("/preview")
    public String preview(
            @ModelAttribute("checkoutForm") CheckoutRequest form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {
        return render(currentUserHelper.requireCurrentUser(), form, model, redirectAttributes);
    }

    @PostMapping
    public String placeOrder(
            @Valid @ModelAttribute("checkoutForm") CheckoutRequest form,
            BindingResult bindingResult,
            HttpServletRequest request,
            Model model,
            RedirectAttributes redirectAttributes) {
        User user = currentUserHelper.requireCurrentUser();
        if (bindingResult.hasErrors()) {
            return render(user, form, model, redirectAttributes);
        }

        List<Order> orders;
        try {
            orders = orderService.placeOrder(user.getId(), form);
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            redirectAttributes.addFlashAttribute("checkoutForm", form);
            return "redirect:/checkout";
        }

        Order first = orders.get(0);
        String orderPage = orders.size() == 1 ? "redirect:/orders/" + first.getOrderCode() : "redirect:/orders";
        if (form.getPaymentMethod() != PaymentMethod.COD) {
            try {
                return "redirect:" + paymentService.startOnlinePayment(
                        user.getId(), first.getOrderGroupCode(), PaymentController.clientIp(request));
            } catch (BusinessException ex) {
                redirectAttributes.addFlashAttribute("errorMessage", "Đơn đã được tạo nhưng chưa thanh toán: "
                        + ex.getMessage() + " " + OrderController.CHOOSE_OTHER_METHOD);
                return "redirect:/orders/" + first.getOrderCode();
            }
        }
        redirectAttributes.addFlashAttribute("successMessage", orders.size() == 1
                ? "Đặt hàng thành công! Mã đơn: " + first.getOrderCode()
                : "Đặt hàng thành công! Giỏ hàng được tách thành " + orders.size() + " đơn theo từng Shop.");
        return orderPage;
    }

    private String render(User user, CheckoutRequest form, Model model, RedirectAttributes redirectAttributes) {
        CartDTO cart = cartService.getCartByUserId(user.getId());
        if (!cart.isCheckoutReady()) {
            redirectAttributes.addFlashAttribute("errorMessage", cart.isEmpty()
                    ? "Giỏ hàng của bạn đang trống."
                    : "Có sản phẩm không thể đặt mua, vui lòng kiểm tra lại giỏ hàng.");
            return "redirect:/cart";
        }
        List<Long> storeIds = cart.getGroups().stream()
                .map(CartStoreGroupDTO::getStoreId)
                .filter(id -> id != null)
                .toList();
        List<Store> cartStores = storeIds.isEmpty() ? List.of() : storeRepository.findAllById(storeIds);
        boolean clickCollectEligible = !cartStores.isEmpty()
                && cartStores.size() == cart.getGroups().size()
                && cartStores.stream().allMatch(s -> Boolean.TRUE.equals(s.getSupportClickCollect()));

        model.addAttribute("quote", pricingService.preview(user.getId(), form));
        model.addAttribute("addresses", addressRepository.findByUserId(user.getId()));
        model.addAttribute("carriers", carrierRepository.findByActiveTrueOrderByBaseFeeAsc());
        model.addAttribute("cartStores", cartStores);
        model.addAttribute("clickCollectEligible", clickCollectEligible);
        model.addAttribute("promotions", promotionService.getUsablePromotions(storeIds));
        model.addAttribute("paymentMethods", PaymentMethod.offered());
        model.addAttribute("availableMethods", PaymentMethod.offered().stream()
                .filter(paymentService::isAvailable).toList());
        model.addAttribute("pageTitle", "Đặt hàng - UTECommerce");
        return "client/checkout";
    }

    private CheckoutRequest defaultForm(User user) {
        CheckoutRequest form = new CheckoutRequest();
        form.setRecipientName(user.getFullName());
        form.setRecipientPhone(user.getPhone());
        List<Address> addresses = addressRepository.findByUserId(user.getId());
        addresses.stream()
                .filter(address -> Boolean.TRUE.equals(address.getIsDefault()))
                .findFirst()
                .or(() -> addresses.stream().findFirst())
                .ifPresent(address -> {
                    form.setRecipientName(address.getRecipientName());
                    form.setRecipientPhone(address.getPhone());
                    form.setShippingAddress(address.getFullAddress());
                });
        carrierRepository.findByActiveTrueOrderByBaseFeeAsc().stream().findFirst()
                .map(ShippingCarrier::getId)
                .ifPresent(form::setCarrierId);
        return form;
    }
}
