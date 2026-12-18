{%- if values.withCache %}
package io.adhar.service.cache;

import java.time.ZoneOffset;

import org.springframework.web.bind.annotation.RestController;

import io.adhar.service.api.CacheApi;
import io.adhar.service.api.model.Lookup;

/**
 * Implements the {@code cache} operations of api/openapi.yaml (the generated
 * {@link CacheApi}). What is cached is the service's own {@link LookupService.Lookup};
 * the contract's {@link Lookup} is made from it at the edge, so the API model can
 * change without invalidating what Valkey already holds.
 */
@RestController
public class CacheController implements CacheApi {

    private final LookupService lookups;

    public CacheController(LookupService lookups) {
        this.lookups = lookups;
    }

    @Override
    public Lookup lookup(String key) {
        LookupService.Lookup found = lookups.find(key);
        return new Lookup(found.key(), found.value(), found.computedAt().atOffset(ZoneOffset.UTC));
    }

    @Override
    public void evict(String key) {
        lookups.evict(key);
    }
}
{%- endif %}
