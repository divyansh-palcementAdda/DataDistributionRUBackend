package com.app.datadistribution.integration.meta.dto;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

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
@JsonIgnoreProperties(ignoreUnknown = true)
public class MetaLeadFieldDataDTO {

    @JsonAlias({"question", "label"})
    private String name;

    private List<String> values;

    private String value;

    public MetaLeadFieldDataDTO(String name, List<String> values) {
        this.name = name;
        this.values = values;
    }

    public List<String> getAllValues() {
        Set<String> uniqueValues = new LinkedHashSet<>();
        if (values != null) {
            for (String v : values) {
                if (v != null && !v.isBlank()) {
                    uniqueValues.add(v.trim());
                }
            }
        }
        if (value != null && !value.isBlank()) {
            uniqueValues.add(value.trim());
        }
        return new ArrayList<>(uniqueValues);
    }

    public String getFirstValue() {
        List<String> all = getAllValues();
        return all.isEmpty() ? null : all.get(0);
    }
}
