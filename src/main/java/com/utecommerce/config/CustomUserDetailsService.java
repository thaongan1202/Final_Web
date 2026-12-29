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

        boolean active = Boolean.TRUE.equals(user.getActive());
        boolean verified = !Boolean.FALSE.equals(user.getEmailVerified());

        return org.springframework.security.core.userdetails.User
                .withUsername(user.getEmail())
                .password(user.getPassword())
                .authorities(Collections.singletonList(new SimpleGrantedAuthority(user.getRole().name())))
                .disabled(!active || !verified)
                .build();
    }
}

