package com.app.datadistribution.dto.datacenter;

import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterCommunityCompletionRequest {

    private String communityRemarks;

    @Valid
    private DataCenterRecordRequest updates;
}
