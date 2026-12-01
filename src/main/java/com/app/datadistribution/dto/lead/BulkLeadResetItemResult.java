package com.app.datadistribution.dto.lead;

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
public class BulkLeadResetItemResult {
    private UUID leadId;
    private String leadCode;
    private String leadName;
    private String outcome; // SUCCESS, SKIPPED, FAILED
    private String previousStatus;
    private String resultingStatus;
    private int clearedHistoryCount;
    private String failureReason;
    private UUID auditLogId;
}
