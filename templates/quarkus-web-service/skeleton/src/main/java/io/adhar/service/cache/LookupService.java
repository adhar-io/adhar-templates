{%- if values.withCache %}
package io.adhar.service.cache;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;

import jakarta.enterprise.context.ApplicationScoped;

import io.adhar.service.api.model.Lookup;
import io.quarkus.cache.CacheInvalidate;
import io.quarkus.cache.CacheKey;
import io.quarkus.cache.CacheResult;

/**
 * A deliberately slow lookup fronted by the Valkey cache. The first call for a
 * key pays the cost; repeat calls (from any replica) return the stored result
 * with its original {@code computedAt} until the TTL expires or it is evicted.
 *
 * <p>Plain Quarkus cache annotations: quarkus-redis-cache makes Valkey the store
 * behind them (TTL and key prefix in application.properties). The annotations
 * work through the CDI proxy, so call these methods from another bean, never
 * from inside this class.
 */
@ApplicationScoped
public class LookupService {

    public static final String CACHE = "lookups";

    @CacheResult(cacheName = CACHE)
    public Lookup find(@CacheKey String key) {
        try {
            Thread.sleep(500); // stands in for a database or downstream call
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return new Lookup(key, key.toUpperCase(Locale.ROOT), OffsetDateTime.now(ZoneOffset.UTC));
    }

    @CacheInvalidate(cacheName = CACHE)
    public void evict(@CacheKey String key) {
    }
}
{%- endif %}
