package com.motobayi.bootstrap.cache;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.cache.RedisCacheConfiguration;

import java.time.Duration;

/**
 * Redis önbellek ayarları.
 *
 * <ul>
 *   <li><b>TTL:</b> her kayıt en geç 10 dakikada düşer. Bir temizleme (evict) kaçırılsa bile
 *       eski veri sınırsız yaşamaz (güvenlik ağı).</li>
 *   <li><b>Anahtar öneki:</b> {@code motobayi::principals::<id>}; aynı Redis'i paylaşan
 *       başka uygulamalarla çakışmaz.</li>
 *   <li><b>transactionAware:</b> {@code @CacheEvict} transaction COMMIT edildikten sonra uygulanır.
 *       Yoksa şu yarış oluşur: cache temizlenir → başka bir istek veritabanından henüz commit
 *       edilmemiş ESKİ veriyi okuyup cache'e geri yazar → değişiklik 10 dakika görünmez.</li>
 *   <li><b>Açılışta yetki önbelleği temizlenir:</b> yeni sürümün migration'ları rol ve sayfa yetkilerini değiştirebilir
 *       (ör. yeni bir ekran). Önbellek Redis'te olduğu için uygulama yeniden başlasa da eski yetkiler 10 dakika
 *       kalırdı.</li>
 * </ul>
 */
@Configuration
@EnableCaching
class CacheConfig {

    @Bean
    RedisCacheManagerBuilderCustomizer redisCacheCustomizer(@Value("${motobayi.cache.ttl}") Duration ttl) {
        return builder -> builder
                .cacheDefaults(RedisCacheConfiguration.defaultCacheConfig()
                        .entryTtl(ttl)
                        .prefixCacheNameWith("motobayi::")
                        .disableCachingNullValues())
                .transactionAware();
    }

    /** Kimlik modülündeki {@code PrincipalService.CACHE}; modülün iç paketine bağlanmamak için ad olarak. */
    static final String PRINCIPALS = "principals";

    @EventListener(ApplicationReadyEvent.class)
    void clearPrincipalsAfterMigrations(ApplicationReadyEvent event) {
        Cache cache = event.getApplicationContext().getBean(CacheManager.class).getCache(PRINCIPALS);
        if (cache != null) {
            cache.clear();
        }
    }
}
