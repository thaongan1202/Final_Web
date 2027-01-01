package com.utecommerce.controller;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.admin.PlatformPromotionRequest;
import com.utecommerce.dto.vendor.StoreRegisterRequest;
import com.utecommerce.dto.vendor.VendorProductRequest;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.Promotion;
import com.utecommerce.entity.ReturnStatus;
import com.utecommerce.entity.Store;
import com.utecommerce.repository.CategoryRepository;
import com.utecommerce.service.OrderService;
import com.utecommerce.service.ReturnService;
import com.utecommerce.service.VendorService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/vendor")
@RequiredArgsConstructor
public class VendorController {

    private final VendorService vendorService;
    private final OrderService orderService;
    private final ReturnService returnService;
    private final CategoryRepository categoryRepository;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping("/register-store")
    @PreAuthorize("isAuthenticated()")
    public String registerStorePage(Model model) {
        Long userId = currentUserHelper.requireCurrentUserId();
        model.addAttribute("existingStore", vendorService.findStoreByOwner(userId).orElse(null));
        if (!model.containsAttribute("storeForm")) {
            model.addAttribute("storeForm", new StoreRegisterRequest());
        }
        model.addAttribute("pageTitle", "Đăng ký mở Cửa hàng - UTECommerce");
        return "vendor/register-store";
    }

    @PostMapping("/register-store")
    @PreAuthorize("isAuthenticated()")
    public String handleRegisterStore(
            @Valid @ModelAttribute("storeForm") StoreRegisterRequest form,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            String msg = bindingResult.getFieldError() != null
                    ? bindingResult.getFieldError().getDefaultMessage()
                    : "Thông tin đăng ký shop không hợp lệ.";
            redirectAttributes.addFlashAttribute("errorMessage", msg);
            return "redirect:/vendor/register-store";
        }
        try {
            Store created = vendorService.registerStore(currentUserHelper.requireCurrentUserId(), form);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã gửi hồ sơ mở Shop \"" + created.getName() + "\"! Vui lòng chờ Admin/Manager phê duyệt.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/vendor/register-store";
    }

    @GetMapping({"", "/", "/dashboard"})
    @PreAuthorize("hasAnyRole('VENDOR', 'ADMIN')")
    public String dashboard(Model model) {
        Long userId = currentUserHelper.requireCurrentUserId();
        var storeOpt = vendorService.findStoreByOwner(userId);
        if (storeOpt.isEmpty()) {
            return "redirect:/vendor/register-store";
        }
        model.addAttribute("store", storeOpt.get());
        model.addAttribute("summary", vendorService.getMyStoreRevenueSummary(userId));
        model.addAttribute("recentOrders", vendorService.getMyStoreOrders(
                userId, null, PageRequest.of(0, 8, Sort.by(Sort.Direction.DESC, "id"))).getContent());
        model.addAttribute("pageTitle", "Kênh Người Bán - Tổng quan Shop");
        return "vendor/dashboard";
    }

    @GetMapping("/store")
    @PreAuthorize("hasAnyRole('VENDOR', 'ADMIN')")
    public String manageStore(Model model) {
        Long userId = currentUserHelper.requireCurrentUserId();
        var storeOpt = vendorService.findStoreByOwner(userId);
        if (storeOpt.isEmpty()) {
            return "redirect:/vendor/register-store";
        }
        Store store = storeOpt.get();
        model.addAttribute("store", store);
        model.addAttribute("storeTypes", Store.StoreType.values());
        model.addAttribute("storeForm", StoreRegisterRequest.builder()
                .name(store.getName())
                .description(store.getDescription())
                .avatarUrl(store.getAvatarUrl())
                .coverUrl(store.getCoverUrl())
                .city(store.getCity())
                .address(store.getAddress())
                .phone(store.getPhone())
                .openingHours(store.getOpeningHours())
                .storeType(store.getStoreType() != null ? store.getStoreType() : Store.StoreType.LOCAL_BRAND)
                .latitude(store.getLatitude())
                .longitude(store.getLongitude())
                .supportClickCollect(Boolean.TRUE.equals(store.getSupportClickCollect()))
                .hasParking(Boolean.TRUE.equals(store.getHasParking()))
                .supportAlteration(Boolean.TRUE.equals(store.getSupportAlteration()))
                .supportInStoreExchange(Boolean.TRUE.equals(store.getSupportInStoreExchange()))
                .build());
        model.addAttribute("pageTitle", "Quản lý Trang chủ & Dịch vụ Shop - Vendor");
        return "vendor/store";
    }

    @PostMapping("/store")
    @PreAuthorize("hasAnyRole('VENDOR', 'ADMIN')")
    public String updateStore(
            @Valid @ModelAttribute("storeForm") StoreRegisterRequest form,
            BindingResult bindingResult,
            @RequestParam(defaultValue = "false") boolean isOpen,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Thông tin cửa hàng không hợp lệ.");
            return "redirect:/vendor/store";
        }
        form.setSupportClickCollect(Boolean.TRUE.equals(form.getSupportClickCollect()));
        form.setHasParking(Boolean.TRUE.equals(form.getHasParking()));
        form.setSupportAlteration(Boolean.TRUE.equals(form.getSupportAlteration()));
        form.setSupportInStoreExchange(Boolean.TRUE.equals(form.getSupportInStoreExchange()));
        try {
            vendorService.updateMyStore(currentUserHelper.requireCurrentUserId(), form, isOpen);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật thông tin & dịch vụ cửa hàng thành công!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/vendor/store";
    }

    @GetMapping("/products")
    @PreAuthorize("hasAnyRole('VENDOR', 'ADMIN')")
    public String manageProducts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(required = false) Long editId,
            Model model) {
        Long userId = currentUserHelper.requireCurrentUserId();
        var storeOpt = vendorService.findStoreByOwner(userId);
        if (storeOpt.isEmpty()) {
            return "redirect:/vendor/register-store";
        }
        model.addAttribute("store", storeOpt.get());
        model.addAttribute("productPage", vendorService.getMyStoreProducts(userId, PageRequest.of(Math.max(0, page), 12)));
        model.addAttribute("categories", categoryRepository.findAllByOrderByNameAsc());
        if (editId != null) {
            try {
                var p = vendorService.getMyStoreProductById(userId, editId);
                var firstVariant = (p.getVariants() != null && !p.getVariants().isEmpty()) ? p.getVariants().get(0) : null;
                model.addAttribute("editingProductId", p.getId());
                model.addAttribute("productForm", VendorProductRequest.builder()
                        .name(p.getName())
                        .categoryId(p.getCategory() != null ? p.getCategory().getId() : null)
                        .basePrice(p.getBasePrice())
                        .defaultSize(firstVariant != null ? firstVariant.getSize() : "M")
                        .defaultColor(firstVariant != null ? firstVariant.getColor() : "Đen")
                        .initialStock(firstVariant != null ? firstVariant.getStockQuantity() : 20)
                        .shortDescription(p.getShortDescription())
                        .description(p.getDescription())
                        .build());
            } catch (BusinessException ex) {
                model.addAttribute("errorMessage", ex.getMessage());
            }
        }
        if (!model.containsAttribute("productForm")) {
            model.addAttribute("productForm", new VendorProductRequest());
        }
        model.addAttribute("pageTitle", "Quản lý Sản phẩm Shop - Vendor");
        return "vendor/products";
    }

    @PostMapping("/products")
    @PreAuthorize("hasAnyRole('VENDOR', 'ADMIN')")
    public String saveProduct(
            @RequestParam(required = false) Long id,
            @Valid @ModelAttribute("productForm") VendorProductRequest form,
            BindingResult bindingResult,
            @RequestParam(required = false) MultipartFile imageFile,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            String msg = bindingResult.getFieldError() != null
                    ? bindingResult.getFieldError().getDefaultMessage()
                    : "Thông tin sản phẩm không hợp lệ.";
            redirectAttributes.addFlashAttribute("errorMessage", msg);
            return "redirect:/vendor/products";
        }
        try {
            vendorService.saveMyProduct(currentUserHelper.requireCurrentUserId(), id, form, imageFile);
            redirectAttributes.addFlashAttribute("successMessage",
                    id == null ? "Đã đăng sản phẩm mới cho Shop!" : "Đã cập nhật sản phẩm!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/vendor/products";
    }

    @PostMapping("/products/{productId}/toggle")
    @PreAuthorize("hasAnyRole('VENDOR', 'ADMIN')")
    public String toggleProduct(@PathVariable Long productId, RedirectAttributes redirectAttributes) {
        try {
            vendorService.toggleMyProductStatus(currentUserHelper.requireCurrentUserId(), productId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật trạng thái sản phẩm.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/vendor/products";
    }

    @GetMapping("/orders")
    @PreAuthorize("hasAnyRole('VENDOR', 'ADMIN')")
    public String manageOrders(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(defaultValue = "0") int page,
            Model model) {
        Long userId = currentUserHelper.requireCurrentUserId();
        var storeOpt = vendorService.findStoreByOwner(userId);
        if (storeOpt.isEmpty()) {
            return "redirect:/vendor/register-store";
        }
        model.addAttribute("store", storeOpt.get());
        model.addAttribute("orderPage", vendorService.getMyStoreOrders(
                userId, status, PageRequest.of(Math.max(0, page), 12, Sort.by(Sort.Direction.DESC, "id"))));
        model.addAttribute("selectedStatus", status);
        model.addAttribute("statuses", OrderStatus.values());
        model.addAttribute("pageTitle", "Quản lý Đơn hàng Shop - Vendor");
        return "vendor/orders";
    }

    @PostMapping("/orders/{orderId}/status")
    @PreAuthorize("hasAnyRole('VENDOR', 'ADMIN')")
    public String updateOrderStatus(
            @PathVariable Long orderId,
            @RequestParam OrderStatus status,
            @RequestParam(required = false) String note,
            RedirectAttributes redirectAttributes) {
        try {
            vendorService.updateMyStoreOrderStatus(currentUserHelper.requireCurrentUserId(), orderId, status, note);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật trạng thái đơn hàng sang " + status + ".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/vendor/orders";
    }

    @PostMapping("/orders/{orderId}/cancel-request")
    @PreAuthorize("hasAnyRole('VENDOR', 'ADMIN')")
    public String resolveCancelRequest(
            @PathVariable Long orderId,
            @RequestParam boolean approve,
            @RequestParam(required = false) String note,
            RedirectAttributes redirectAttributes) {
        try {
            orderService.resolveCancelRequest(orderId, currentUserHelper.requireCurrentUserId(), approve, note);
            redirectAttributes.addFlashAttribute("successMessage",
                    approve ? "Đã chấp nhận hủy đơn hàng theo yêu cầu của khách (đã hoàn kho & hoàn tiền nếu có)."
                            : "Đã từ chối yêu cầu hủy đơn. Đơn hàng sẽ tiếp tục được xử lý/giao bình thường.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/vendor/orders";
    }

    @GetMapping("/returns")
    @PreAuthorize("hasAnyRole('VENDOR', 'ADMIN')")
    public String manageReturns(
            @RequestParam(required = false) ReturnStatus status,
            @RequestParam(defaultValue = "0") int page,
            Model model) {
        Long userId = currentUserHelper.requireCurrentUserId();
        var storeOpt = vendorService.findStoreByOwner(userId);
        if (storeOpt.isEmpty()) {
            return "redirect:/vendor/register-store";
        }
        model.addAttribute("store", storeOpt.get());
        model.addAttribute("returnPage", returnService.getVendorReturns(userId, status, PageRequest.of(Math.max(0, page), 12)));
        model.addAttribute("selectedStatus", status);
        model.addAttribute("statuses", ReturnStatus.values());
        model.addAttribute("pageTitle", "Yêu cầu Đổi trả của Shop - Vendor");
        return "vendor/returns";
    }

    @PostMapping("/returns/{returnId}/approve")
    @PreAuthorize("hasAnyRole('VENDOR', 'ADMIN')")
    public String approveReturn(
            @PathVariable Long returnId,
            @RequestParam(required = false) String note,
            RedirectAttributes redirectAttributes) {
        try {
            returnService.approveByVendor(returnId, currentUserHelper.requireCurrentUserId(), note);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã chấp nhận yêu cầu đổi trả, hoàn tồn kho và hoàn tiền về ví khách hàng.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/vendor/returns";
    }

    @PostMapping("/returns/{returnId}/reject")
    @PreAuthorize("hasAnyRole('VENDOR', 'ADMIN')")
    public String rejectReturn(
            @PathVariable Long returnId,
            @RequestParam String note,
            RedirectAttributes redirectAttributes) {
        try {
            returnService.rejectByVendor(returnId, currentUserHelper.requireCurrentUserId(), note);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã từ chối yêu cầu đổi trả và hoàn lại trạng thái Đã giao cho đơn hàng.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/vendor/returns";
    }

    @GetMapping("/promotions")
    @PreAuthorize("hasAnyRole('VENDOR', 'ADMIN')")
    public String managePromotions(@RequestParam(defaultValue = "0") int page, Model model) {
        Long userId = currentUserHelper.requireCurrentUserId();
        var storeOpt = vendorService.findStoreByOwner(userId);
        if (storeOpt.isEmpty()) {
            return "redirect:/vendor/register-store";
        }
        model.addAttribute("store", storeOpt.get());
        model.addAttribute("promotionPage", vendorService.getMyStorePromotions(userId, PageRequest.of(Math.max(0, page), 12)));
        model.addAttribute("discountTypes", new Promotion.DiscountType[]{
                Promotion.DiscountType.PERCENTAGE, Promotion.DiscountType.FIXED_AMOUNT});
        if (!model.containsAttribute("promotionForm")) {
            model.addAttribute("promotionForm", new PlatformPromotionRequest());
        }
        model.addAttribute("pageTitle", "Khuyến mãi của Shop - Vendor");
        return "vendor/promotions";
    }

    @PostMapping("/promotions")
    @PreAuthorize("hasAnyRole('VENDOR', 'ADMIN')")
    public String createPromotion(
            @Valid @ModelAttribute("promotionForm") PlatformPromotionRequest form,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            String msg = bindingResult.getFieldError() != null
                    ? bindingResult.getFieldError().getDefaultMessage()
                    : "Thông tin khuyến mãi không hợp lệ.";
            redirectAttributes.addFlashAttribute("errorMessage", msg);
            return "redirect:/vendor/promotions";
        }
        try {
            vendorService.createMyStorePromotion(currentUserHelper.requireCurrentUserId(), form);
            redirectAttributes.addFlashAttribute("successMessage", "Đã tạo mã khuyến mãi riêng cho Shop!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/vendor/promotions";
    }

    @PostMapping("/promotions/{promotionId}/toggle")
    @PreAuthorize("hasAnyRole('VENDOR', 'ADMIN')")
    public String togglePromotion(@PathVariable Long promotionId, RedirectAttributes redirectAttributes) {
        try {
            vendorService.toggleMyStorePromotion(currentUserHelper.requireCurrentUserId(), promotionId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật trạng thái khuyến mãi Shop.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/vendor/promotions";
    }

    @GetMapping("/revenue")
    @PreAuthorize("hasAnyRole('VENDOR', 'ADMIN')")
    public String revenue(Model model) {
        Long userId = currentUserHelper.requireCurrentUserId();
        var storeOpt = vendorService.findStoreByOwner(userId);
        if (storeOpt.isEmpty()) {
            return "redirect:/vendor/register-store";
        }
        model.addAttribute("store", storeOpt.get());
        model.addAttribute("summary", vendorService.getMyStoreRevenueSummary(userId));
        model.addAttribute("deliveredOrders", vendorService.getMyStoreOrders(
                userId, OrderStatus.DELIVERED, PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "id"))).getContent());
        model.addAttribute("pageTitle", "Doanh thu & Ví Shop - Vendor");
        return "vendor/revenue";
    }
}
