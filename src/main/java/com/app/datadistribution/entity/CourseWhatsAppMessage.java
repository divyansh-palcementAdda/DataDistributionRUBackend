package com.app.datadistribution.entity;

import java.util.Locale;

import com.app.datadistribution.common.BaseEntity;
import com.app.datadistribution.enums.WhatsAppMessageType;
import com.app.datadistribution.enums.WhatsAppTemplateScope;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
    name = "course_whatsapp_messages",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_cwm_scope_message_type", columnNames = {"scope_key", "message_type"})
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseWhatsAppMessage extends BaseEntity {

    public static final String GLOBAL_SCOPE_KEY = "GLOBAL";

    @Enumerated(EnumType.STRING)
    @Column(name = "template_scope", nullable = false, length = 20)
    @Builder.Default
    private WhatsAppTemplateScope templateScope = WhatsAppTemplateScope.COURSE;

    @Column(name = "scope_key", nullable = false, length = 64)
    private String scopeKey;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", nullable = true)
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "program_id")
    private Program program;

    @Enumerated(EnumType.STRING)
    @Column(name = "message_type", nullable = false, length = 60)
    private WhatsAppMessageType messageType;

    @Column(name = "title", length = 200)
    private String title;

    @Column(name = "message_body", nullable = false, columnDefinition = "TEXT")
    private String messageBody;

    @Column(name = "enabled", nullable = false)
    @Builder.Default
    private boolean enabled = true;

    @Column(name = "notes", length = 500)
    private String notes;

    @PrePersist
    @PreUpdate
    public void syncScopeFields() {
        if (this.templateScope == null) {
            this.templateScope = (this.course != null)
                    ? WhatsAppTemplateScope.COURSE
                    : WhatsAppTemplateScope.GLOBAL;
        }
        if (this.templateScope == WhatsAppTemplateScope.GLOBAL) {
            this.course = null;
            this.program = null;
            this.scopeKey = GLOBAL_SCOPE_KEY;
        } else {
            this.scopeKey = (this.course != null && this.course.getId() != null)
                    ? this.course.getId().toString().toLowerCase(Locale.ROOT)
                    : "";
        }
    }
}
