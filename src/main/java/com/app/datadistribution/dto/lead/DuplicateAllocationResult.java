package com.app.datadistribution.dto.lead;

import com.app.datadistribution.entity.Lead;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DuplicateAllocationResult {
    private boolean allocated;
    private Lead lead;
    private String reason;
}
