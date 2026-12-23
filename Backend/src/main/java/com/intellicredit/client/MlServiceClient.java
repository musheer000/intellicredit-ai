package com.intellicredit.client;

import java.util.Map;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/**
 * Spring Declarative HTTP Interface client for the Python ML Credit Intelligence Microservice.
 */
@HttpExchange(accept = "application/json", contentType = "application/json")
public interface MlServiceClient {

    @PostExchange("/ml/predict-pd")
    Map<String, Object> predictPd(@RequestBody Map<String, Object> payload);

    @PostExchange("/ml/credit-coach")
    Map<String, Object> creditCoach(@RequestBody Map<String, Object> payload);

    @PostExchange("/ml/underwriter-deep-dive")
    Map<String, Object> underwriterDeepDive(@RequestBody Map<String, Object> payload);

    @PostExchange("/ml/counterfactual-whatif")
    Map<String, Object> counterfactualWhatIf(@RequestBody Map<String, Object> payload);

    @PostExchange("/ml/document-nlp-risk")
    Map<String, Object> documentNlpRisk(@RequestBody Map<String, Object> payload);
}
