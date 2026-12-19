package com.motobayi.bootstrap.web;

import com.motobayi.shared.domain.ConcurrencyConflictException;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.ForbiddenException;
import com.motobayi.shared.domain.NotFoundException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * Tüm API için tek ve tutarlı hata modeli: RFC 9457 "Problem Details" (application/problem+json).
 *
 * <p>Her hata gövdesinde şunlar olur: {@code type}, {@code title}, {@code status}, {@code detail}
 * ve bizim eklediğimiz {@code code} (makine-okunur hata anahtarı). Frontend tek bir yerde
 * bu formatı ayrıştırarak kullanıcıya mesaj gösterir.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final String TYPE_BASE = "https://motobayi.local/problems/";

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail notFound(NotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ex.code(), ex.getMessage());
    }

    /** Veri (kiracı) bazlı yetki: kimlik doğru, ama bu kayıt üzerinde yetki yok. */
    @ExceptionHandler(ForbiddenException.class)
    ProblemDetail forbidden(ForbiddenException ex) {
        return problem(HttpStatus.FORBIDDEN, ex.code(), ex.getMessage());
    }

    @ExceptionHandler(ConcurrencyConflictException.class)
    ProblemDetail staleVersion(ConcurrencyConflictException ex) {
        return problem(HttpStatus.CONFLICT, ex.code(), ex.getMessage());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ProblemDetail unreadable(Exception ex) {
        return problem(HttpStatus.BAD_REQUEST, "request.malformed", "İstek okunamadı: alan tipleri veya JSON biçimi hatalı");
    }

    /** İş kuralı ihlali: istek sözdizimsel olarak doğru ama iş açısından işlenemez → 422. */
    @ExceptionHandler(DomainException.class)
    ProblemDetail domain(DomainException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, ex.code(), ex.getMessage());
    }

    /** Yükleme sınırı (spring.servlet.multipart) aşıldı: dosya uygulamaya hiç ulaşmadan reddedilir. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail tooLarge(MaxUploadSizeExceededException ex) {
        return problem(HttpStatus.CONTENT_TOO_LARGE, "upload.too-large", "Dosya çok büyük (en fazla 10 MB)");
    }

    /** Bean Validation hataları: alan bazında liste döneriz ki form ilgili alanı işaretleyebilsin. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException ex) {
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "validation.failed", "İstek doğrulamadan geçmedi");
        List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> Map.of("field", fe.getField(),
                        "message", String.valueOf(fe.getDefaultMessage())))
                .toList();
        pd.setProperty("errors", errors);
        return pd;
    }

    /**
     * Optimistic locking çakışması: iki kullanıcı aynı kaydı aynı anda değiştirdi, ikincisi reddedildi.
     * 409 döneriz; istemci kaydı yeniden okuyup tekrar denemelidir.
     */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail conflict(ObjectOptimisticLockingFailureException ex) {
        return problem(HttpStatus.CONFLICT, "concurrency.conflict",
                "Kayıt siz düzenlerken başka biri tarafından değiştirildi. Lütfen yenileyip tekrar deneyin.");
    }

    private static ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create(TYPE_BASE + code));
        pd.setTitle(status.getReasonPhrase());
        pd.setProperty("code", code);
        return pd;
    }
}
