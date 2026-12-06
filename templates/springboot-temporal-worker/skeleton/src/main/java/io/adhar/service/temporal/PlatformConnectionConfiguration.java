package io.adhar.service.temporal;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires {@link PlatformConnection} into the Temporal starter, after refusing a
 * configuration the worker must not start with: the pod then fails at once,
 * naming the variable, instead of polling the wrong namespace or sending its
 * token in clear text.
 */
@Configuration(proxyBeanMethods = false)
public class PlatformConnectionConfiguration {

    @Bean
    PlatformConnection platformConnection(PlatformTemporalProperties properties,
                                          @Value("${spring.temporal.namespace:default}") String namespace) {
        List<String> problems = properties.problems(namespace);
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Temporal connection refused: " + String.join("; ", problems));
        }
        ClientCredentialsTokenSupplier tokens = properties.authenticated()
                ? new ClientCredentialsTokenSupplier(properties.oidc())
                : null;
        return new PlatformConnection(properties, tokens);
    }
}
