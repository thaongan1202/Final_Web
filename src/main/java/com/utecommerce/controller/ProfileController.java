package com.utecommerce.controller;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.entity.Address;
import com.utecommerce.entity.User;
import com.utecommerce.repository.AddressRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.AccountIdentityService;
import com.utecommerce.service.CloudinaryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.transaction.annotation.Transactional;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

@Controller
@RequiredArgsConstructor
public class ProfileController {

    private final CurrentUserHelper currentUserHelper;
    private final UserRepository userRepository;
    private final AddressRepository addressRepository;
    private final AccountIdentityService accountIdentityService;
    private final CloudinaryService cloudinaryService;

    @GetMapping("/profile")
    public String profile(Model model) {
        User user = currentUserHelper.requireCurrentUser();
        model.addAttribute("pageTitle", "Hồ sơ cá nhân - UTECommerce");
        model.addAttribute("profileUser", user);
        model.addAttribute("defaultAddress", addressRepository.findByUserIdAndIsDefaultTrue(user.getId()).orElse(null));
        return "account/profile";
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
