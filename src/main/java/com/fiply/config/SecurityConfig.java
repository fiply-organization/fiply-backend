package com.fiply.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableConfigurationProperties({CorsProperties.class, AuthRateLimitProperties.class})
public class SecurityConfig {

    @Bean
    @SuppressWarnings("java:S4502")
    SecurityFilterChain filterChain(HttpSecurity http,
                                    Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter,
                                    ProblemDetailAuthenticationHandler problemDetails) {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(Customizer.withDefaults())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info", "/actuator/prometheus").permitAll()
                .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                .requestMatchers("/api/health").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/sports/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/scoring-rules").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/app-version").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/account-export/*").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/competitions/*/standings").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/competitions/*/bracket").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/competitions/*/leaders").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/competitions/*/players").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/competitions/*/teams").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/fixtures/*").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/fixtures/*/players").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/fixtures/*/candidates").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/fixtures/*/events").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/fixtures/*/lineups").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/fixtures/*/stats").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/fixtures/*/form").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/petitions/*").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/petition-signatures").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/petition-signatures/confirm").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/petition-signatures/withdraw").permitAll()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated()
            )
            .exceptionHandling(handling -> handling
                    .authenticationEntryPoint(problemDetails)
                    .accessDeniedHandler(problemDetails))
            .oauth2ResourceServer(oauth2 -> oauth2
                    .authenticationEntryPoint(problemDetails)
                    .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)));
        return http.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(CorsProperties cors) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(cors.allowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of(RequestIdFilter.HEADER));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
