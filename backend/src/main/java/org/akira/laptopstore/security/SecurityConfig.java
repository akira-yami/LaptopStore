package org.akira.laptopstore.security;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.List;

import org.akira.laptopstore.security.filter.JwtAuthenticationFilter;
import org.akira.laptopstore.security.oauth2.OAuth2LoginFailureHandler;
import org.akira.laptopstore.security.oauth2.OAuth2LoginSuccessHandler;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import lombok.RequiredArgsConstructor;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

        private static final List<String> DEFAULT_ALLOWED_ORIGIN_PATTERNS = List.of(
                        "http://localhost:5173",
                        "http://localhost:3000",
                        "http://127.0.0.1:*");

        private final JwtAuthenticationFilter jwtAuthenticationFilter;
        private final JwtAuthenticationEntryPoint authenticationEntryPoint;
        private final CustomAccessDeniedHandler accessDeniedHandler;
        private final ObjectProvider<OAuth2LoginSuccessHandler> oAuth2SuccessHandlerProvider;
        private final ObjectProvider<OAuth2LoginFailureHandler> oAuth2FailureHandlerProvider;

        @Value("${app.cors.allowed-origin-patterns:http://localhost:5173,http://localhost:3000,http://127.0.0.1:*}")
        private String allowedOriginPatterns;

        @Value("${app.swagger.enabled:true}")
        private boolean swaggerEnabled;

        @Bean
        public SecureRandom secureRandom() {
                return new SecureRandom();
        }

        @Bean
        public PasswordEncoder passwordEncoder() {
                return new BCryptPasswordEncoder();
        }

        @Bean
        public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
                return configuration.getAuthenticationManager();
        }

        /**
         * OAuth2 Authorization Code flow: chỉ dùng session tạm thời cho
         * state/authorization request.
         */
        @Bean
        @Order(1)
        public SecurityFilterChain oauth2SecurityFilterChain(
                        HttpSecurity http, ObjectProvider<ClientRegistrationRepository> clientRegistrations)
                        throws Exception {
                http.securityMatcher("/oauth2/**", "/login/oauth2/**")
                                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                                .csrf(csrf -> csrf.disable());

                ClientRegistrationRepository registrations = clientRegistrations.getIfAvailable();
                if (registrations == null) {
                        return http.authorizeHttpRequests(auth -> auth.anyRequest().denyAll())
                                        .exceptionHandling(errors -> errors
                                                        .authenticationEntryPoint(authenticationEntryPoint))
                                        .build();
                }

                OAuth2LoginSuccessHandler successHandler = oAuth2SuccessHandlerProvider.getIfAvailable();
                OAuth2LoginFailureHandler failureHandler = oAuth2FailureHandlerProvider.getIfAvailable();
                return http.sessionManagement(
                                session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                                .oauth2Login(oauth2 -> {
                                        oauth2.clientRegistrationRepository(registrations);
                                        if (successHandler != null) {
                                                oauth2.successHandler(successHandler);
                                        }
                                        if (failureHandler != null) {
                                                oauth2.failureHandler(failureHandler);
                                        }
                                })
                                .build();
        }

        @Bean
        @Order(2)
        public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
                http
                                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                                .csrf(csrf -> csrf.disable()) // Tắt CSRF vì dùng JWT
                                .sessionManagement(session -> session
                                                .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                                .exceptionHandling(ex -> ex
                                                .authenticationEntryPoint(authenticationEntryPoint)
                                                .accessDeniedHandler(accessDeniedHandler))
                                .authorizeHttpRequests(auth -> {
                                        // Public endpoints
                                        auth.requestMatchers("/api/v1/auth/**", "/api/v1/ai/**", "/api/v1/ping",
                                                        "/api/v1/health").permitAll();
                                        auth.requestMatchers(HttpMethod.GET, "/api/v1/products/**", "/api/v1/brands/**",
                                                        "/api/v1/categories/**", "/api/v1/reviews/**",
                                                        "/api/v1/discovery/**",
                                                        "/api/v1/coupons/featured")
                                                        .permitAll();
                                        auth.requestMatchers(HttpMethod.POST,
                                                        "/api/v1/chatbot/chat",
                                                        "/api/v1/chatbot/contextual-chat",
                                                        "/api/v1/smartfit/recommend")
                                                        .permitAll();
                                        auth.requestMatchers(
                                                        "/api/v1/chatbot/index-product/**",
                                                        "/api/v1/chatbot/index-all",
                                                        "/api/v1/chatbot/embedding-status")
                                                        .hasRole("ADMIN");
                                        // Swagger / OpenAPI docs (mở khi bật app.swagger.enabled=true cho dev/demo)
                                        if (swaggerEnabled) {
                                                auth.requestMatchers(HttpMethod.GET, "/v3/api-docs", "/v3/api-docs/**",
                                                                "/swagger-ui.html", "/swagger-ui/**").permitAll();
                                                auth.requestMatchers(HttpMethod.HEAD, "/v3/api-docs", "/v3/api-docs/**",
                                                                "/swagger-ui.html", "/swagger-ui/**").permitAll();
                                        }
                                        // Ảnh sản phẩm tĩnh và avatar người dùng: thẻ <img> không gửi JWT nên phải
                                        // public (GET/HEAD)
                                        auth.requestMatchers(HttpMethod.GET, "/uploads/**", "/api/v1/users/*/avatar",
                                                        "/api/v1/products/media/**").permitAll();
                                        auth.requestMatchers(HttpMethod.HEAD, "/uploads/**", "/api/v1/users/*/avatar",
                                                        "/api/v1/products/media/**").permitAll();
                                        // VNPay không có JWT của user trong hệ thống
                                        auth.requestMatchers(
                                                        "/api/v1/payments/vnpay/ipn",
                                                        "/api/v1/payments/vnpay/return")
                                                        .permitAll();
                                        auth.requestMatchers("/error").permitAll();
                                        // Procurement: STAFF & ADMIN được xem, tạo phiếu nhập và xác nhận nhận hàng;
                                        // chỉ ADMIN hậu kiểm hủy/đóng phiếu
                                        auth.requestMatchers(HttpMethod.POST,
                                                        "/api/v1/staff/purchase-orders/*/cancel",
                                                        "/api/v1/staff/purchase-orders/*/close")
                                                        .hasRole("ADMIN");
                                        // Staff endpoints
                                        auth.requestMatchers("/api/v1/staff/**").hasAnyRole("STAFF", "ADMIN");
                                        // Catalog nội bộ: STAFF chỉ được xem (GET); mọi thao tác tạo/sửa/xóa/upload
                                        // thuộc ADMIN
                                        auth.requestMatchers(HttpMethod.GET,
                                                        "/api/v1/admin/products/**",
                                                        "/api/v1/admin/brands/**",
                                                        "/api/v1/admin/categories/**")
                                                        .hasAnyRole("STAFF", "ADMIN");
                                        // Admin endpoints
                                        auth.requestMatchers("/api/v1/admin/**").hasRole("ADMIN");
                                        // Mua hàng (giỏ + checkout/tạo đơn) chỉ dành cho tài khoản có ROLE_USER;
                                        // matcher cụ thể phải đứng trước /me/** (Spring xét theo thứ tự, first match
                                        // wins)
                                        auth.requestMatchers("/api/v1/me/cart/**", "/api/v1/me/orders/**")
                                                        .hasRole("USER");
                                        // Authenticated endpoints
                                        // (profile/addresses/email/password/coupons/loyalty/store-credit)
                                        auth.requestMatchers("/api/v1/me/**").authenticated();
                                        auth.anyRequest().authenticated();
                                })
                                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

                return http.build();
        }

        @Bean
        public CorsConfigurationSource corsConfigurationSource() {
                CorsConfiguration config = new CorsConfiguration();
                List<String> origins = Arrays
                                .stream((allowedOriginPatterns == null ? "" : allowedOriginPatterns).split(","))
                                .map(String::trim)
                                .filter(s -> !s.isEmpty())
                                .toList();
                config.setAllowedOriginPatterns(origins.isEmpty() ? DEFAULT_ALLOWED_ORIGIN_PATTERNS : origins);
                config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
                config.setAllowedHeaders(List.of("*"));
                config.setAllowCredentials(true);
                config.setMaxAge(3600L);

                UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
                source.registerCorsConfiguration("/**", config);
                return source;
        }
}
