package com.app.datadistribution.entity;

import com.app.datadistribution.common.BaseEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
    name = "data_center_user_permissions",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_dcup_user_perm", columnNames = {"user_id", "permission_name"})
    },
    indexes = {
        @Index(name = "idx_dcup_user", columnList = "user_id")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterUserPermission extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "permission_name", nullable = false, length = 120)
    private String permissionName;

    /**
     * GRANT or REVOKE override on top of the user's role permissions.
     */
    @Column(name = "grant_type", nullable = false, length = 20)
    @Builder.Default
    private String grantType = "GRANT";
}
