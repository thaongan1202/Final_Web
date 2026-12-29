package com.utecommerce.config;

import com.utecommerce.entity.User;
import com.utecommerce.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final CustomUserDetailsService userDetailsService;
    private final UserRepository userRepository;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .userDetailsService(userDetailsService)
            .csrf(csrf -> csrf.ignoringRequestMatchers("/ws-utecommerce/**", "/ws/**", "/api/v1/payments/**"))
            .authorizeHttpRequests(auth -> auth
                // Tài nguyên tĩnh và các trang công khai
                .requestMatchers(
                    "/",
                    "/home",
                    "/products/**",
                    "/stores/**",
                    "/login",
                    "/register",
                    "/verify-otp/**",
                    "/forgot-password/**",
                    "/css/**",
                    "/js/**",
                    "/images/**",
                    "/webjars/**",
                    "/ws-utecommerce/**",
                    "/ws/**"
                ).permitAll()
                // Khu vực Quản trị viên & Manager (MVC + REST API)
                .requestMatchers("/admin/**", "/manager/**", "/api/v1/admin/**").hasAnyRole("ADMIN", "MANAGER")
                // Đăng ký mở Shop dành cho mọi tài khoản đã đăng nhập
                .requestMatchers("/vendor/register-store/**").authenticated()
                // Khu vực Người bán (Vendor)
                .requestMatchers("/vendor/**", "/api/v1/vendor/**").hasAnyRole("VENDOR", "ADMIN")
                // Khu vực Shipper
                .requestMatchers("/shipper/**", "/api/v1/shipper/**").hasAnyRole("SHIPPER", "ADMIN")
                // Các trang & API cần đăng nhập
                .requestMatchers(
                    "/profile/**",
                    "/account/**",
                    "/wishlist/**",
                    "/checkout/**",
                    "/orders/**",
                    "/cart/**",
                    "/api/v1/notifications/**"
                ).authenticated()
                .anyRequest().permitAll()
            )
            .formLogin(form -> form
                .loginPage("/login")
                .loginProcessingUrl("/login")
                .defaultSuccessUrl("/", false)
                .failureHandler(authenticationFailureHandler())
                .permitAll()
            )
            .rememberMe(remember -> remember
                .key("utecommerce-remember-me-secret-2026")
                .tokenValiditySeconds(86400 * 7)
            )
            .logout(logout -> logout
                .logoutUrl("/logout")
                .logoutSuccessUrl("/login?logout=true")
                .invalidateHttpSession(true)
                .deleteCookies("JSESSIONID", "remember-me")
                .permitAll()
            );

        return http.build();
    }

    @Bean
    public AuthenticationFailureHandler authenticationFailureHandler() {
        return (request, response, exception) -> {
            if (exception instanceof DisabledException) {
                String login = request.getParameter("username");
                String identity = login == null ? "" : login.trim();
                Optional<User> userOpt = identity.contains("@")
                        ? userRepository.findByEmail(identity.toLowerCase(Locale.ROOT))
                        : userRepository.findByUsernameIgnoreCase(identity);
                if (userOpt.isPresent() && Boolean.TRUE.equals(userOpt.get().getActive())
                        && Boolean.FALSE.equals(userOpt.get().getEmailVerified())) {
                    String encodedEmail = URLEncoder.encode(userOpt.get().getEmail(), StandardCharsets.UTF_8);
                    response.sendRedirect("/login?unverified=true&email=" + encodedEmail);
                    return;
                }
                response.sendRedirect("/login?locked=true");
                return;
            }
            response.sendRedirect("/login?error=true");
        };
    }
}
