package io.adhar.service;

import io.adhar.service.api.ServiceApi;
import io.adhar.service.api.model.ServiceInfo;

/**
 * The landing page and the probe the Rollout calls. Paths, methods and media
 * types come from {@link ServiceApi}, which the build generates from
 * {@code api/openapi.yaml}: change the contract there, and this class stops
 * compiling until it matches.
 */
public class GreetingResource implements ServiceApi {

    @Override
    public ServiceInfo index() {
        return new ServiceInfo().service("${{ values.name }}").status(ServiceInfo.StatusEnum.OK);
    }

    @Override
    public String healthz() {
        return "ok";
    }
}
