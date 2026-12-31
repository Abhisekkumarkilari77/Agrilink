package com.agrilink.config;

import org.springframework.http.HttpStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationEntryPoint unauthorizedHandler;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .exceptionHandling(exception -> exception
                .authenticationEntryPoint(unauthorizedHandler)
                .accessDeniedHandler((request, response, ex) -> response.setStatus(HttpStatus.FORBIDDEN.value())))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // Public endpoints
                .requestMatchers("/auth/**").permitAll()
                .requestMatchers("/email/**").hasAnyRole("ADMIN", "SUPER_ADMIN")
                .requestMatchers("/products/**").permitAll()
                .requestMatchers("/products/search/**").permitAll()
                .requestMatchers("/customer/farmers/**").permitAll()
                .requestMatchers("/settings/public").permitAll()
                .requestMatchers(HttpMethod.GET, "/uploads/files/**").permitAll()
                .requestMatchers("/customer/**").authenticated()
                .requestMatchers(HttpMethod.GET, "/products/**").permitAll()
                // Swagger
                .requestMatchers("/swagger-ui/**", "/api-docs/**", "/swagger-ui.html").permitAll()
                // Actuator
                .requestMatchers("/actuator/**").permitAll()
                // Admin endpoints
                .requestMatchers("/admin/**").hasAnyRole("ADMIN", "SUPER_ADMIN")
                // Farmer endpoints
                .requestMatchers("/farmer/**").hasRole("FARMER")
                // Delivery endpoints
                .requestMatchers("/delivery/**").hasRole("DELIVERY")
                // Orders endpoints
                .requestMatchers("/orders/customer/**").hasRole("CUSTOMER")
                .requestMatchers("/orders/farmer/**").hasRole("FARMER")
                .requestMatchers("/orders/delivery/**").hasRole("DELIVERY")
                .requestMatchers("/orders/**").authenticated()
                // Payment endpoints
                .requestMatchers("/payments/**").authenticated()
                // Everything else needs auth
                .anyRequest().authenticated()
            );

        http.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
