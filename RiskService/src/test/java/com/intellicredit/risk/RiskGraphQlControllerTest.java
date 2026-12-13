package com.intellicredit.risk;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class RiskGraphQlControllerTest {

    @Test
    void cqrsStoreIngestsKafkaJsonAndGraphQlSimulatesRisk() {
        RiskEventStore store = new RiskEventStore(new ObjectMapper());
        store.consumeLoanEvent("""
                {"loanId":9,"eventType":"FRAUD_ALERT","status":"SUBMITTED","actorEmail":"a@test.com","message":"High risk","timestamp":"2026-12-12T10:00:00Z"}
                """);

        var snapshot = store.getSnapshot();
        assertThat(snapshot.totalEventsProcessed()).isEqualTo(1);
        assertThat(snapshot.fraudAlertsDetected()).isEqualTo(1);
        assertThat(store.getEventsForLoan("9")).hasSize(1);

        RiskGraphQlController controller = new RiskGraphQlController(store);
        var sim = controller.simulateCreditRisk(new RiskGraphQlController.RiskSimulationInput(
                35000.0, 120000.0, 770, 36, 0, "SME Expansion"
        ));
        assertThat(sim.capitalVerdict()).isEqualTo("CAPITAL_EFFICIENT");
        assertThat(sim.creditVar99()).isGreaterThanOrEqualTo(sim.expectedCreditLoss());
    }
}
