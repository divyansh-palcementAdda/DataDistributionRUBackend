package com.app.datadistribution.dto.lead;

import java.util.List;
import java.util.UUID;

import com.app.datadistribution.enums.ResetHistoryHandling;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
public class BulkLeadResetToRawRequest {

    @NotEmpty(message = "At least one lead ID is required")
    private List<UUID> leadIds;

    @NotNull(message = "History handling option is required (PRESERVE or CLEAR)")
    private ResetHistoryHandling historyHandling;

    @Size(max = 500, message = "Reason must be at most 500 characters")
    private String reason;
}
