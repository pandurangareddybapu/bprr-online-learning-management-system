package com.bprr.lms.identity.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.time.Duration;
import java.util.List;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class SecurityConfig {

    @ConfigurationProperties("lms.security")
    record SecurityProperties(List<String> corsAllowedOrigins, boolean adminMfaRequired) {
        SecurityProperties {
            if (corsAllowedOrigins == null) corsAllowedOrigins = List.of("http://localhost:3000");
        }
    }

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, UserProvisioningService provisioning, SecurityProperties props) throws Exception {
        http
            .cors(c -> c.configurationSource(cors(props)))
            // Stateless bearer-token API: no cookies or server sessions are used, so CSRF tokens are not applicable.
            .csrf(c -> c.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .headers(h -> h
                .contentTypeOptions(c -> {})
                .frameOptions(f -> f.deny())
                .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(Duration.ofDays(365).toSeconds()))
                .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/actuator/health/**", "/actuator/info", "/actuator/prometheus").permitAll()
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                .requestMatchers("/media/hls/**", "/media/public/**").permitAll() // signed-token / public-asset checks in controller
                .requestMatchers(HttpMethod.POST, "/api/v1/payments/webhooks/**").permitAll() // provider signature verified
                .requestMatchers(HttpMethod.GET,
                        "/api/v1/courses", "/api/v1/courses/**", "/api/v1/categories/**", "/api/v1/categories",
                        "/api/v1/instructors/*", "/api/v1/instructors/*/courses", "/api/v1/certificates/verify/**",
                        "/api/v1/subscription-plans", "/api/v1/learning-paths/**", "/api/v1/learning-paths",
                        "/api/v1/bundles", "/api/v1/bundles/**").permitAll()
                .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(jwt -> new LmsAuthenticationToken(provisioning.resolve(jwt), jwt))))
            .addFilterAfter(new MfaEnforcementFilter(props.adminMfaRequired()), BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    private static CorsConfigurationSource cors(SecurityProperties props) {
        CorsConfiguration c = new CorsConfiguration();
        c.setAllowedOrigins(props.corsAllowedOrigins());
        c.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        c.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key", "X-Correlation-Id"));
        c.setExposedHeaders(List.of("X-Correlation-Id", "RateLimit-Limit", "RateLimit-Remaining", "Retry-After", "ETag"));
        c.setAllowCredentials(false);
        c.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", c);
        source.registerCorsConfiguration("/media/**", c);
        return source;
    }
}
