package com.intellicredit.kafka;

import com.intellicredit.domain.LoanStatus;
import java.time.Instant;

public record LoanEvent(
        Long loanId,
        String eventType,
        LoanStatus status,
        String actorEmail,
        String message,
        Instant timestamp
) {}
