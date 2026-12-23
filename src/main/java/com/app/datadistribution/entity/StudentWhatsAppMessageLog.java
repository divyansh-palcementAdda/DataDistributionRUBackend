package com.app.datadistribution.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import com.app.datadistribution.common.BaseEntity;
import com.app.datadistribution.enums.WhatsAppAttemptStatus;
import com.app.datadistribution.enums.WhatsAppMessageType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "student_whatsapp_message_logs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StudentWhatsAppMessageLog extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lead_id", nullable = false)
    private Lead lead;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id")
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_whatsapp_message_id")
    private CourseWhatsAppMessage courseWhatsAppMessage;

    @Enumerated(EnumType.STRING)
    @Column(name = "message_type", nullable = false, length = 60)
    private WhatsAppMessageType messageType;

    @Column(name = "initiating_user_id")
    private UUID initiatingUserId;

    @Column(name = "initiating_user_name", length = 150)
    private String initiatingUserName;

    @Column(name = "assigned_counselor_id")
    private UUID assignedCounselorId;

    @Column(name = "assigned_counselor_name", length = 150)
    private String assignedCounselorName;

    @Column(name = "recipient_phone_masked", length = 40)
    private String recipientPhoneMasked;

    @Column(name = "alternate_number_used", nullable = false)
    @Builder.Default
    private boolean alternateNumberUsed = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "result_status", nullable = false, length = 50)
    private WhatsAppAttemptStatus resultStatus;

    @Column(name = "whats_app_opened", nullable = false)
    @Builder.Default
    private boolean whatsAppOpened = false;

    @Column(name = "opened_at")
    private LocalDateTime openedAt;

    @Column(name = "poster_image_id")
    private UUID posterImageId;

    @Column(name = "details", length = 1000)
    private String details;
}
