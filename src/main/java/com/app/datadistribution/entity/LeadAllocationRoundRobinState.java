package com.app.datadistribution.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import com.app.datadistribution.common.BaseEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
    name = "lead_allocation_round_robin_states",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_lar_rr_department", columnNames = "department_id"),
        @UniqueConstraint(name = "uk_lar_rr_rule", columnNames = "rule_id")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LeadAllocationRoundRobinState extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id", unique = true)
    private Department department;

    @Column(name = "rule_id", unique = true)
    private UUID ruleId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "last_assigned_user_id")
    private User lastAssignedUser;

    @Column(name = "last_assigned_at")
    private LocalDateTime lastAssignedAt;
}
