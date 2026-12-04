package com.app.datadistribution.entity;

import com.app.datadistribution.common.BaseEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Database-backed course alias mapped to a canonical {@link Course} record.
 * Used by dynamic course resolution (e.g., Meta Lead Ads) without hardcoding aliases in code.
 */
@Entity
@Table(name = "course_aliases", indexes = {
        @Index(name = "idx_course_alias_norm", columnList = "normalized_alias"),
        @Index(name = "idx_course_alias_course_id", columnList = "course_id")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseAlias extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Column(name = "alias_name", nullable = false, length = 150)
    private String aliasName;

    @Column(name = "normalized_alias", nullable = false, length = 150)
    private String normalizedAlias;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;
}
