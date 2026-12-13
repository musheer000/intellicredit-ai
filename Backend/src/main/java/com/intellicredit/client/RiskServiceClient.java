package com.intellicredit.client;

import java.util.Map;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/**
 * Spring Declarative HTTP Interface client for the Risk Intelligence Microservice.
 */
@HttpExchange(accept = "application/json", contentType = "application/json")
public interface RiskServiceClient {

    @PostExchange("/graphql")
    Map<String, Object> queryGraphQl(@RequestBody Map<String, Object> body);
}
