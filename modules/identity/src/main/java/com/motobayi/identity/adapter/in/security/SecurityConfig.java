package com.motobayi.identity.adapter.in.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Güvenlik zinciri.
 *
 * <ul>
 *   <li><b>Stateless:</b> sunucuda oturum yok; her istek kendi JWT'sini taşır. Bu yüzden uygulama
 *       yatayda çoğaltılabilir (sticky session gerekmez).</li>
 *   <li><b>CSRF kapalı:</b> CSRF, tarayıcının çerezi otomatik göndermesini istismar eder. Biz kimliği
 *       çerezle değil Authorization başlığıyla taşıyoruz; tarayıcı bunu kendiliğinden eklemez.</li>
 *   <li><b>Varsayılan red:</b> açıkça izin verilmeyen her yol reddedilir.</li>
 *   <li><b>Sayfa yetkisi:</b> controller metotlarında {@code @PreAuthorize("hasAuthority('SAYFA:SEVİYE')")}.</li>
 * </ul>
 */
@Configuration
@EnableMethodSecurity
class SecurityConfig {

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, JwtUserAuthenticationConverter converter) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**", "/actuator/info", "/actuator/prometheus").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(converter))
                        .authenticationEntryPoint(ProblemJsonSecurityHandlers.unauthorized()))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(ProblemJsonSecurityHandlers.unauthorized())
                        .accessDeniedHandler(ProblemJsonSecurityHandlers.forbidden()));
        return http.build();
    }
}
