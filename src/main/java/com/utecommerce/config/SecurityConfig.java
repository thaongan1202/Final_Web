package com.utecommerce.config;

import com.utecommerce.entity.User;
import com.utecommerce.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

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
    private final JwtTokenProvider jwtTokenProvider;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .userDetailsService(userDetailsService)
            .csrf(csrf -> csrf.ignoringRequestMatchers(
                    "/ws-utecommerce/**", "/ws/**", "/api/v1/payments/**", "/api/v1/auth/**"))
            .authorizeHttpRequests(auth -> auth
                // Tài nguyên tĩnh và các trang công khai
                .requestMatchers(
                    "/",
                    "/home",
                    "/health",
                    "/products/**",
                    "/collections/**",
                    "/stores/**",
                    "/login",
                    "/register",
                    "/verify-otp/**",
                    "/forgot-password/**",
                    "/api/v1/auth/login",
                    "/api/v1/auth/logout",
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
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
            .formLogin(form -> form
                .loginPage("/login")
                .loginProcessingUrl("/login")
                .successHandler(authenticationSuccessHandler())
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
                .deleteCookies("JSESSIONID", "remember-me", JwtTokenProvider.JWT_COOKIE_NAME)
                .permitAll()
            );

        return http.build();
    }

    @Bean
    public AuthenticationSuccessHandler authenticationSuccessHandler() {
        SavedRequestAwareAuthenticationSuccessHandler delegate = new SavedRequestAwareAuthenticationSuccessHandler();
        delegate.setDefaultTargetUrl("/");
        return (request, response, authentication) -> {
            if (authentication != null && authentication.getName() != null) {
                String name = authentication.getName();
                Optional<User> userOpt = name.contains("@")
                        ? userRepository.findByEmail(name.toLowerCase(Locale.ROOT))
                        : userRepository.findByUsernameIgnoreCase(name);
                userOpt.ifPresent(u -> {
                    String token = jwtTokenProvider.generateToken(u);
                    response.addCookie(jwtTokenProvider.createJwtCookie(token, request.isSecure()));
                });
            }
            delegate.onAuthenticationSuccess(request, response, authentication);
        };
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
