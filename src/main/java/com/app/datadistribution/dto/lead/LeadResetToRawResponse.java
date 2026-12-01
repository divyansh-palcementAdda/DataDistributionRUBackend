package com.app.datadistribution.dto.lead;

import java.time.LocalDateTime;
import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LeadResetToRawResponse {
    private LeadResponse lead;
    private UUID leadId;
    private String leadCode;
    private String previousStatus;
    private String previousStatusCode;
    private String resultingStatus;
    private String resultingStatusCode;
    private String historyHandling;
    private int clearedHistoryCount;
    private UUID auditLogId;
    private LocalDateTime resetAt;
}
