package com.intellicredit.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CreditAppraisalEngineTest {

    private final CreditAppraisalEngine engine = new CreditAppraisalEngine();

    @Test
    void computesDscrEarningsReconciliationAndSampleMemo() {
        var report = engine.buildSamplePublicMemo();
        assertThat(report.dscr()).isGreaterThan(1.25);
        assertThat(report.icr()).isGreaterThan(1.5);
        assertThat(report.earningsQualityVerdict()).isEqualTo("RECONCILED_CLEAN");
        assertThat(report.securityPerfectionStatus()).isEqualTo("PERFECTED_CERSAI_TITLE_CLEAR");
        assertThat(report.earlyWarningStatus()).isEqualTo("STANDARD_PERFORMING");
        assertThat(report.creditMemoDraft()).contains("CREDIT APPRAISAL MEMORANDUM (CAM)");
    }
}
