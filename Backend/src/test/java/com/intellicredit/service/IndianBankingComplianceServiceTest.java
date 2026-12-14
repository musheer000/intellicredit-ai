package com.intellicredit.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

class IndianBankingComplianceServiceTest {

    private final IndianBankingComplianceService service = new IndianBankingComplianceService();

    @Test
    void validatesPanAndVerhoeffAadhaar() {
        var valid = service.validateIndianKyc("ABCDE1234F", "999941057058");
        assertThat(valid.panValid()).isTrue();
        assertThat(valid.aadhaarValid()).isTrue();
        assertThat(valid.maskedPan()).isEqualTo("ABXXXX234F");
        assertThat(valid.maskedAadhaar()).isEqualTo("XXXX-XXXX-7058");
        assertThat(valid.ckycStatus()).isEqualTo("CKYC_VERIFIED_EKYC_READY");

        var invalid = service.validateIndianKyc("BADPAN", "999941057059");
        assertThat(invalid.panValid()).isFalse();
        assertThat(invalid.aadhaarValid()).isFalse();
        assertThat(invalid.ckycStatus()).isEqualTo("MANUAL_KYC_REQUIRED");
    }

    @Test
    void buildsRbiKfsWithPslAndGstBreakdown() {
        Map<String, Object> preview = service.buildRbiPreview(
                new BigDecimal("10000"),
                24,
                "SME Equipment Expansion",
                765,
                28.0,
                9.5,
                "ABCDE1234F",
                "999941057058"
        );
        var kfs = (IndianBankingComplianceService.RbiKfsReport) preview.get("kfs");
        assertThat(kfs.cibilBand()).isEqualTo("CIBIL Prime (750-900)");
        assertThat(kfs.pslCategory()).isEqualTo("PSL_MSME");
        assertThat(kfs.pslEligible()).isTrue();
        assertThat(kfs.foirCompliant()).isTrue();
        assertThat(kfs.coolingOffDays()).isEqualTo(3);
        assertThat(kfs.processingFeeInr()).isEqualByComparingTo("8400.00");
        assertThat(kfs.gstOnFeeInr()).isEqualByComparingTo("1512.00");
    }
}
