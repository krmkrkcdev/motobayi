package com.motobayi.accounting.adapter.out.export;

import com.motobayi.accounting.api.AccountingEvents;
import com.motobayi.accounting.application.port.AccountingExportPort;
import com.motobayi.accounting.application.port.ExportDiagnostics;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;
import io.github.resilience4j.timelimiter.TimeLimiter;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;

/**
 * Dış sistem çağrısını üç katmanla sarar (dıştan içe):
 * <pre>
 * Retry ─→ CircuitBreaker ─→ TimeLimiter ─→ simülatör (sanal thread'de)
 * </pre>
 * <ul>
 *   <li><b>TimeLimiter:</b> yanıt süre sınırını aşarsa beklemeyi bırakır ({@link TimeoutException}).</li>
 *   <li><b>CircuitBreaker:</b> son çağrıların hata oranı eşiği aşarsa devre açılır: bir süre dış sistem hiç
 *       çağrılmaz, hemen {@link CallNotPermittedException}. Süre dolunca birkaç deneme çağrısıyla yarı açık.</li>
 *   <li><b>Retry:</b> geçici hatada artan beklemeyle yeniden dener. Devre açıksa denemez (anlamı yok).</li>
 * </ul>
 * Sıranın anlamı: her deneme devre kesiciden geçer, yani tekrarlar da hata oranına sayılır; zaman aşımı da bir hatadır.
 * Ayarlar {@code application.yml}'de ({@code resilience4j.*.instances.accountingExport}).
 */
@Component
class ResilientAccountingExport implements AccountingExportPort, ExportDiagnostics {

    static final String NAME = "accountingExport";

    private final SimulatedAccountingSystem system;
    private final CircuitBreaker circuitBreaker;
    private final Retry retry;
    private final TimeLimiter timeLimiter;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    ResilientAccountingExport(SimulatedAccountingSystem system, CircuitBreakerRegistry circuitBreakers, RetryRegistry retries,
                              TimeLimiterRegistry timeLimiters) {
        this.system = system;
        this.circuitBreaker = circuitBreakers.circuitBreaker(NAME);
        this.retry = retries.retry(NAME);
        this.timeLimiter = timeLimiters.timeLimiter(NAME);
    }

    @Override
    public String export(AccountingEvents.InvoiceIssued invoice) {
        Callable<String> limited = TimeLimiter.decorateFutureSupplier(timeLimiter,
                () -> CompletableFuture.supplyAsync(() -> system.receive(invoice), executor));
        Callable<String> guarded = CircuitBreaker.decorateCallable(circuitBreaker, limited);
        Callable<String> retried = Retry.decorateCallable(retry, guarded);
        try {
            return retried.call();
        } catch (CallNotPermittedException e) {
            throw new ExportFailedException("Devre açık: muhasebe programı son çağrılarda çok hata verdi, bir süre çağrılmayacak", true, e);
        } catch (TimeoutException e) {
            throw new ExportFailedException("Muhasebe programı %d deneme boyunca süre sınırında yanıt vermedi"
                    .formatted(retry.getRetryConfig().getMaxAttempts()), false, e);
        } catch (Exception e) {
            throw new ExportFailedException("%d denemeden sonra: %s".formatted(retry.getRetryConfig().getMaxAttempts(), e.getMessage()), false, e);
        }
    }

    @Override
    public Circuit circuit() {
        CircuitBreaker.Metrics m = circuitBreaker.getMetrics();
        return new Circuit(circuitBreaker.getState().name(), m.getFailureRate(), m.getNumberOfBufferedCalls(), m.getNumberOfFailedCalls(),
                m.getNumberOfNotPermittedCalls());
    }

    @Override
    public Limits limits() {
        return new Limits(timeLimiter.getTimeLimiterConfig().getTimeoutDuration(), retry.getRetryConfig().getMaxAttempts(),
                circuitBreaker.getCircuitBreakerConfig().getFailureRateThreshold(),
                circuitBreaker.getCircuitBreakerConfig().getWaitIntervalFunctionInOpenState().apply(1) == null ? Duration.ZERO
                        : Duration.ofMillis(circuitBreaker.getCircuitBreakerConfig().getWaitIntervalFunctionInOpenState().apply(1)));
    }

    @Override
    public Simulator simulator() {
        SimulatedAccountingSystem.Settings s = system.settings();
        return new Simulator(s.minLatency(), s.maxLatency(), s.errorRate(), s.slowRate(), s.slowLatency(), system.calls());
    }

    @Override
    public void configureSimulator(Duration minLatency, Duration maxLatency, double errorRate, double slowRate) {
        system.configure(new SimulatedAccountingSystem.Settings(minLatency, maxLatency, errorRate, slowRate, system.settings().slowLatency()));
    }

    @Override
    public void resetCircuit() {
        circuitBreaker.reset();
    }
}
