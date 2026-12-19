package com.motobayi.identity.adapter.in.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.io.IOException;

/**
 * 401 ve 403 yanıtlarını da uygulamanın geri kalanıyla aynı RFC 9457 formatında döner.
 * (Bu hatalar Spring MVC'ye ulaşmadan güvenlik filtresinde oluştuğu için @RestControllerAdvice
 * onları yakalayamaz; burada ayrıca ele alıyoruz.)
 */
final class ProblemJsonSecurityHandlers {

    static AuthenticationEntryPoint unauthorized() {
        return (request, response, ex) -> {
            response.setHeader("WWW-Authenticate", "Bearer");
            write(response, HttpStatus.UNAUTHORIZED, "auth.unauthenticated", "Oturum açmanız gerekiyor");
        };
    }

    static AccessDeniedHandler forbidden() {
        return (request, response, ex) ->
                write(response, HttpStatus.FORBIDDEN, "auth.forbidden", "Bu işlem için yetkiniz yok");
    }

    /** 429: istek sınırı aşıldı. {@code Retry-After}: istemci kaç saniye sonra yeniden denesin. */
    static void tooManyRequests(HttpServletResponse response, long retryAfterSeconds) throws IOException {
        response.setHeader("Retry-After", Long.toString(retryAfterSeconds));
        write(response, HttpStatus.TOO_MANY_REQUESTS, "rate-limit.exceeded", "Çok fazla istek gönderildi, biraz sonra yeniden deneyin");
    }

    private static void write(HttpServletResponse response, HttpStatus status, String code, String detail) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("""
                {"type":"https://motobayi.local/problems/%s","title":"%s","status":%d,"detail":"%s","code":"%s"}"""
                .formatted(code, status.getReasonPhrase(), status.value(), detail, code));
    }

    private ProblemJsonSecurityHandlers() {
    }
}
