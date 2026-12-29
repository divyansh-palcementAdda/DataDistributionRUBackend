package com.app.datadistribution.dto.datacenter;

import com.app.datadistribution.enums.DataCenterValidationStatus;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterValidationDecisionRequest {

    @NotNull(message = "Validation outcome is required (VALIDATED, WRONG_NUMBER, or BAD)")
    private DataCenterValidationStatus outcome;

    private String rejectionReason;

    private String validationRemarks;

    @Valid
    private DataCenterRecordRequest updates;
}
