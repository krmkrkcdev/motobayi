package com.motobayi.identity.adapter.in.security;

import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Kullanıcı başına istek sınırı: her kullanıcı her {@code refreshPeriod} içinde en çok {@code limitForPeriod} istek
 * yapabilir; fazlası beklemeden 429 alır ({@code Retry-After} başlığıyla).
 *
 * <ul>
 *   <li>Neden kullanıcı başına: bir kullanıcının hatalı bir betiği (ya da sonsuz döngüye giren bir ekran) diğer
 *       kiracıların işini yavaşlatmasın. IP başına sınır, aynı ofisteki herkesi tek kişi sayardı.</li>
 *   <li>Kimlik doğrulamasından <b>sonra</b> çalışır (anahtar JWT'deki kullanıcı). Kimliksiz istekler zaten 401 alır.</li>
 *   <li>Resilience4j {@link RateLimiter}: süre dilimine göre izin sayar; {@code timeoutDuration = 0} ile izin yoksa
 *       beklemez, hemen "hayır" der.</li>
 *   <li>Sınır uygulama örneği başınadır; N örnekte toplam sınır N katıdır. Ortak sınır gerekirse (ör. API ağ geçidi ya da
 *       Redis tabanlı sayaç) bu sınıf yerine o kullanılır.</li>
 * </ul>
 */
class ApiRateLimitFilter extends OncePerRequestFilter {

    private final RateLimiterConfig config;
    private final long retryAfterSeconds;
    private final Map<String, RateLimiter> limiters = new ConcurrentHashMap<>();

    ApiRateLimitFilter(int limitForPeriod, Duration refreshPeriod) {
        this.config = RateLimiterConfig.custom()
                .limitForPeriod(limitForPeriod)
                .limitRefreshPeriod(refreshPeriod)
                .timeoutDuration(Duration.ZERO)
                .build();
        this.retryAfterSeconds = Math.max(1, (refreshPeriod.toMillis() + 999) / 1000);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null) {
            chain.doFilter(request, response);
            return;
        }
        RateLimiter limiter = limiters.computeIfAbsent(auth.getName(), user -> RateLimiter.of("api-" + user, config));
        if (!limiter.acquirePermission()) {
            ProblemJsonSecurityHandlers.tooManyRequests(response, retryAfterSeconds);
            return;
        }
        chain.doFilter(request, response);
    }

    /** Test ve izleme için: şu an takip edilen kullanıcı sayısı. */
    int trackedUsers() {
        return limiters.size();
    }
}
