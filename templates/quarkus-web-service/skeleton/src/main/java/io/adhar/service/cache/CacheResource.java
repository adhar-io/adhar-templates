{%- if values.withCache %}
package io.adhar.service.cache;

import jakarta.inject.Inject;

import io.adhar.service.api.CacheApi;
import io.adhar.service.api.model.Lookup;

/** {@code GET/DELETE /cache/{key}}, as {@link CacheApi} (generated from api/openapi.yaml) declares them. */
public class CacheResource implements CacheApi {

    @Inject
    LookupService lookups;

    @Override
    public Lookup lookup(String key) {
        return lookups.find(key);
    }

    @Override
    public void evict(String key) {
        lookups.evict(key);
    }
}
{%- endif %}
