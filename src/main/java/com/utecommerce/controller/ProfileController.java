package com.utecommerce.controller;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.entity.Address;
import com.utecommerce.entity.User;
import com.utecommerce.entity.WalletTransaction;
import com.utecommerce.repository.AddressRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.repository.WalletTransactionRepository;
import com.utecommerce.service.AccountIdentityService;
import com.utecommerce.service.CloudinaryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.transaction.annotation.Transactional;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

@Controller
@RequiredArgsConstructor
public class ProfileController {

    private final CurrentUserHelper currentUserHelper;
    private final UserRepository userRepository;
    private final AddressRepository addressRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final AccountIdentityService accountIdentityService;
    private final CloudinaryService cloudinaryService;
    private final PasswordEncoder passwordEncoder;

    @GetMapping("/profile")
    public String profile(Model model) {
        User user = currentUserHelper.requireCurrentUser();
        List<Address> addresses = addressRepository.findByUserId(user.getId());
        Address defaultAddr = addresses.stream()
                .filter(a -> Boolean.TRUE.equals(a.getIsDefault()))
                .findFirst()
                .orElse(addresses.isEmpty() ? null : addresses.get(0));
        model.addAttribute("pageTitle", "Hồ sơ cá nhân - UTECommerce");
        model.addAttribute("profileUser", user);
        model.addAttribute("addresses", addresses);
        model.addAttribute("defaultAddress", defaultAddr);
        return "account/profile";
    }

    @GetMapping("/account/wallet")
    public String wallet(Model model) {
        User user = currentUserHelper.requireCurrentUser();
        List<WalletTransaction> transactions = walletTransactionRepository.findByUserIdOrderByCreatedAtDesc(user.getId());
        BigDecimal balance = user.getWalletBalance() != null ? user.getWalletBalance() : BigDecimal.ZERO;
        BigDecimal totalRefunded = transactions.stream()
                .map(WalletTransaction::getAmount)
                .filter(a -> a != null && a.signum() > 0)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        model.addAttribute("pageTitle", "Ví UTECommerce - Lịch sử hoàn tiền");
        model.addAttribute("profileUser", user);
        model.addAttribute("walletBalance", balance);
        model.addAttribute("totalRefunded", totalRefunded);
        model.addAttribute("transactions", transactions);
        return "account/wallet";
    }

    @PostMapping("/profile")
    public String updateProfile(
            @RequestParam String fullName,
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) MultipartFile avatar,
            RedirectAttributes redirectAttributes) {
        User user = currentUserHelper.requireCurrentUser();
        if (fullName == null || fullName.trim().length() < 2) {
            redirectAttributes.addFlashAttribute("errorMessage", "Họ tên phải có ít nhất 2 ký tự.");
            return "redirect:/profile";
        }
        user.setFullName(fullName.trim());
        user.setPhone(phone == null || phone.isBlank() ? null : phone.trim());
        if (avatar != null && !avatar.isEmpty()) {
            try {
                user.setAvatarUrl(cloudinaryService.uploadImage(avatar, "utecommerce/avatars"));
            } catch (IOException | RuntimeException e) {
                redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
                return "redirect:/profile";
            }
        }
        userRepository.save(user);
        redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật hồ sơ cá nhân.");
        return "redirect:/profile";
    }

    @PostMapping("/profile/address")
    @Transactional
    public String updateDefaultAddress(
            @RequestParam String recipientName,
            @RequestParam String phone,
            @RequestParam String province,
            @RequestParam String district,
            @RequestParam String ward,
            @RequestParam String street,
            RedirectAttributes redirectAttributes) {
        User user = currentUserHelper.requireCurrentUser();
        List<String> values = List.of(recipientName, phone, province, district, ward, street);
        if (values.stream().anyMatch(value -> value == null || value.isBlank())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Vui lòng nhập đầy đủ thông tin địa chỉ mặc định.");
            return "redirect:/profile";
        }
        List<Address> addresses = addressRepository.findByUserId(user.getId());
        Address address = addresses.stream().filter(a -> Boolean.TRUE.equals(a.getIsDefault())).findFirst()
                .orElseGet(() -> Address.builder().user(user).isDefault(true).build());
        addresses.forEach(existingAddress -> existingAddress.setIsDefault(false));
        address.setRecipientName(recipientName.trim());
        address.setPhone(phone.trim());
        address.setProvince(province.trim());
        address.setDistrict(district.trim());
        address.setWard(ward.trim());
        address.setStreet(street.trim());
        address.setIsDefault(true);
        addressRepository.saveAll(addresses);
        addressRepository.save(address);
        redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật địa chỉ mặc định.");
        return "redirect:/profile";
    }

    @PostMapping("/profile/addresses")
    @Transactional
    public String addAddress(
            @RequestParam String recipientName,
            @RequestParam String phone,
            @RequestParam String province,
            @RequestParam String district,
            @RequestParam String ward,
            @RequestParam String street,
            @RequestParam(defaultValue = "false") boolean makeDefault,
            RedirectAttributes redirectAttributes) {
        User user = currentUserHelper.requireCurrentUser();
        List<String> values = List.of(recipientName, phone, province, district, ward, street);
        if (values.stream().anyMatch(value -> value == null || value.isBlank())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Vui lòng nhập đầy đủ thông tin địa chỉ nhận hàng.");
            return "redirect:/profile";
        }
        List<Address> existing = addressRepository.findByUserId(user.getId());
        boolean isDefault = makeDefault || existing.isEmpty();
        if (isDefault) {
            existing.forEach(a -> a.setIsDefault(false));
            addressRepository.saveAll(existing);
        }
        Address created = Address.builder()
                .user(user)
                .recipientName(recipientName.trim())
                .phone(phone.trim())
                .province(province.trim())
                .district(district.trim())
                .ward(ward.trim())
                .street(street.trim())
                .isDefault(isDefault)
                .build();
        addressRepository.save(created);
        redirectAttributes.addFlashAttribute("successMessage", "Đã thêm địa chỉ nhận hàng mới.");
        return "redirect:/profile";
    }

    @PostMapping("/profile/addresses/{addressId}/edit")
    @Transactional
    public String editAddress(
            @PathVariable Long addressId,
            @RequestParam String recipientName,
            @RequestParam String phone,
            @RequestParam String province,
            @RequestParam String district,
            @RequestParam String ward,
            @RequestParam String street,
            RedirectAttributes redirectAttributes) {
        User user = currentUserHelper.requireCurrentUser();
        List<String> values = List.of(recipientName, phone, province, district, ward, street);
        if (values.stream().anyMatch(value -> value == null || value.isBlank())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Vui lòng nhập đầy đủ thông tin địa chỉ khi chỉnh sửa.");
            return "redirect:/profile";
        }
        Address target = addressRepository.findByUserId(user.getId()).stream()
                .filter(a -> a.getId().equals(addressId))
                .findFirst()
                .orElse(null);
        if (target == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không tìm thấy địa chỉ cần chỉnh sửa.");
            return "redirect:/profile";
        }
        target.setRecipientName(recipientName.trim());
        target.setPhone(phone.trim());
        target.setProvince(province.trim());
        target.setDistrict(district.trim());
        target.setWard(ward.trim());
        target.setStreet(street.trim());
        addressRepository.save(target);
        redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật địa chỉ nhận hàng.");
        return "redirect:/profile";
    }

    @PostMapping("/profile/change-password")
    @Transactional
    public String changePassword(
            @RequestParam String currentPassword,
            @RequestParam String newPassword,
            @RequestParam String confirmPassword,
            RedirectAttributes redirectAttributes) {
        User user = currentUserHelper.requireCurrentUser();
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPassword())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Mật khẩu hiện tại không chính xác.");
            return "redirect:/profile";
        }
        if (newPassword == null || !newPassword.matches("^(?=.*[A-Za-z])(?=.*[0-9])[A-Za-z0-9!\"#$%&'()*+,\\-./:;<=>?@\\[\\]^_`{|}~]{8,20}$")) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Mật khẩu mới phải từ 8 đến 20 ký tự, gồm cả chữ cái và chữ số (không chứa khoảng trắng).");
            return "redirect:/profile";
        }
        if (!newPassword.equals(confirmPassword)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Xác nhận mật khẩu mới không khớp.");
            return "redirect:/profile";
        }
        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Mật khẩu mới phải khác mật khẩu hiện tại.");
            return "redirect:/profile";
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        redirectAttributes.addFlashAttribute("successMessage", "Đã đổi mật khẩu thành công!");
        return "redirect:/profile";
    }

    @PostMapping("/profile/addresses/{addressId}/default")
    @Transactional
    public String setDefaultAddress(@PathVariable Long addressId, RedirectAttributes redirectAttributes) {
        User user = currentUserHelper.requireCurrentUser();
        List<Address> existing = addressRepository.findByUserId(user.getId());
        boolean found = false;
        for (Address a : existing) {
            boolean match = a.getId().equals(addressId);
            a.setIsDefault(match);
            if (match) {
                found = true;
            }
        }
        if (!found) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không tìm thấy địa chỉ của bạn.");
            return "redirect:/profile";
        }
        addressRepository.saveAll(existing);
        redirectAttributes.addFlashAttribute("successMessage", "Đã đặt địa chỉ nhận hàng mặc định.");
        return "redirect:/profile";
    }

    @PostMapping("/profile/addresses/{addressId}/delete")
    @Transactional
    public String deleteAddress(@PathVariable Long addressId, RedirectAttributes redirectAttributes) {
        User user = currentUserHelper.requireCurrentUser();
        List<Address> existing = addressRepository.findByUserId(user.getId());
        Address target = existing.stream().filter(a -> a.getId().equals(addressId)).findFirst().orElse(null);
        if (target == null) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không tìm thấy địa chỉ cần xóa.");
            return "redirect:/profile";
        }
        boolean wasDefault = Boolean.TRUE.equals(target.getIsDefault());
        addressRepository.delete(target);
        if (wasDefault) {
            existing.stream()
                    .filter(a -> !a.getId().equals(addressId))
                    .findFirst()
                    .ifPresent(next -> {
                        next.setIsDefault(true);
                        addressRepository.save(next);
                    });
        }
        redirectAttributes.addFlashAttribute("successMessage", "Đã xóa địa chỉ nhận hàng.");
        return "redirect:/profile";
    }

    @PostMapping("/profile/email/request")
    public String requestEmailChange(@RequestParam String newEmail, RedirectAttributes redirectAttributes) {
        User user = currentUserHelper.requireCurrentUser();
        try {
            accountIdentityService.requestEmailChange(user, newEmail);
            redirectAttributes.addFlashAttribute("successMessage", "Mã OTP đã được gửi đến Gmail mới.");
            redirectAttributes.addFlashAttribute("pendingEmail", newEmail.trim());
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/profile";
    }

    @PostMapping("/profile/email/confirm")
    public String confirmEmailChange(
            @RequestParam String otp,
            RedirectAttributes redirectAttributes,
            HttpServletRequest request,
            HttpServletResponse response) {
        User user = currentUserHelper.requireCurrentUser();
        if (!accountIdentityService.confirmEmailChange(user, otp)) {
            redirectAttributes.addFlashAttribute("errorMessage", "OTP không đúng, đã hết hạn hoặc đã vượt quá số lần thử.");
            return "redirect:/profile";
        }

        UserDetails principal = new org.springframework.security.core.userdetails.User(
                user.getEmail(), user.getPassword(),
                Collections.singletonList(new SimpleGrantedAuthority(user.getRole().name())));
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        SecurityContextHolder.setContext(context);
        new org.springframework.security.web.context.HttpSessionSecurityContextRepository()
                .saveContext(context, request, response);
        response.addHeader("Set-Cookie", "remember-me=; Max-Age=0; Path=/; HttpOnly; SameSite=Lax");
        redirectAttributes.addFlashAttribute("successMessage", "Đã xác nhận và cập nhật Gmail mới.");
        return "redirect:/profile";
    }
}
