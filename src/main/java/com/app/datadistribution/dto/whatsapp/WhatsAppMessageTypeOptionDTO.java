package com.app.datadistribution.dto.whatsapp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WhatsAppMessageTypeOptionDTO {
    private String code;
    private String displayName;
    private String description;
    private boolean registrationFormLinkPreferred;
}
