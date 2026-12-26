package com.utecommerce.config;

import com.utecommerce.entity.User;
import com.utecommerce.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Collections;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String login) throws UsernameNotFoundException {
        String identity = login == null ? "" : login.trim();
        User user = (identity.contains("@")
                ? userRepository.findByEmail(identity.toLowerCase(java.util.Locale.ROOT))
                : userRepository.findByUsernameIgnoreCase(identity))
                .orElseThrow(() -> new UsernameNotFoundException("Không tìm thấy tài khoản: " + identity));

        if (!Boolean.TRUE.equals(user.getActive())) {
            throw new UsernameNotFoundException("Tài khoản của bạn đã bị khóa hoặc chưa kích hoạt!");
        }
        if (Boolean.FALSE.equals(user.getEmailVerified())) {
            throw new UsernameNotFoundException("Tài khoản chưa xác thực mã OTP qua Email!");
        }

        return new org.springframework.security.core.userdetails.User(
                user.getEmail(),
                user.getPassword(),
                Collections.singletonList(new SimpleGrantedAuthority(user.getRole().name()))
        );
    }
}

