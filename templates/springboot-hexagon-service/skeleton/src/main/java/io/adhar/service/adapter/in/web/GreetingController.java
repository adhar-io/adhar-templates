package io.adhar.service.adapter.in.web;

import java.util.List;

import org.springframework.web.bind.annotation.RestController;

import io.adhar.service.adapter.in.web.api.GreetingsApi;
import io.adhar.service.adapter.in.web.api.ServiceApi;
import io.adhar.service.adapter.in.web.api.model.Greeting;
import io.adhar.service.adapter.in.web.api.model.ServiceInfo;
import io.adhar.service.domain.port.in.GreetingUseCase;

/**
 * Inbound (driving) adapter — translates HTTP to the inbound port.
 *
 * <p>The HTTP side is the contract, api/openapi.yaml: this class implements the
 * interfaces generated from it at build time ({@code adapter.in.web.api}), so the
 * paths, parameters and statuses are the contract's, and a change to it that this
 * class does not follow fails the build. The contract's {@link Greeting} is made from
 * the domain's at the edge; the domain model stays free of HTTP and JSON.
 */
@RestController
public class GreetingController implements ServiceApi, GreetingsApi {

    private final GreetingUseCase useCase;

    public GreetingController(GreetingUseCase useCase) {
        this.useCase = useCase;
    }

    @Override
    public ServiceInfo index() {
        return new ServiceInfo("${{ values.name }}", ServiceInfo.StatusEnum.OK);
    }

    @Override
    public Greeting greet(String name) {
        return toApi(useCase.greet(name));
    }

    @Override
    public List<Greeting> greetings() {
        return useCase.history().stream().map(GreetingController::toApi).toList();
    }

    private static Greeting toApi(io.adhar.service.domain.model.Greeting greeting) {
        return new Greeting(greeting.id(), greeting.message());
    }
}
