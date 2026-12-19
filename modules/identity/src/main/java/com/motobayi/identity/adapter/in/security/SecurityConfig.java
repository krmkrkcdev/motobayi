package com.motobayi.identity.adapter.in.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;

import java.time.Duration;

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
 *   <li><b>İstek sınırı:</b> kimliği doğrulanmış her kullanıcıya ayrı sınır ({@link ApiRateLimitFilter}).</li>
 *   <li><b>Güvenlik başlıkları:</b> API yalnızca JSON döner; tarayıcıya "bu yanıtı çerçeveye koyma, betik çalıştırma,
 *       içerik türünü tahmin etme, adresi başka siteye sızdırma" denir. Swagger UI kendi dosyalarını aynı kaynaktan yükler.</li>
 * </ul>
 */
@Configuration
@EnableMethodSecurity
class SecurityConfig {

    /** API ve Swagger UI için: her şey aynı kaynaktan; çerçeveleme, eklenti ve dış betik yok. */
    static final String CONTENT_SECURITY_POLICY = "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; "
            + "script-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'";

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, JwtUserAuthenticationConverter converter,
                                    @Value("${motobayi.security.rate-limit.limit-for-period:100}") int limitForPeriod,
                                    @Value("${motobayi.security.rate-limit.refresh-period:1s}") Duration refreshPeriod) throws Exception {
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
                        .accessDeniedHandler(ProblemJsonSecurityHandlers.forbidden()))
                .addFilterAfter(new ApiRateLimitFilter(limitForPeriod, refreshPeriod), BearerTokenAuthenticationFilter.class)
                .headers(h -> h
                        .contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY))
                        .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                        .frameOptions(f -> f.deny())
                        .addHeaderWriter(new StaticHeadersWriter("Permissions-Policy", "camera=(), microphone=(), geolocation=()"))
                        .addHeaderWriter(new StaticHeadersWriter("Cross-Origin-Opener-Policy", "same-origin")));
        return http.build();
    }
}
