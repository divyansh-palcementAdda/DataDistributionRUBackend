package com.app.datadistribution.service.impl;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.app.datadistribution.common.PageResponseDTO;
import com.app.datadistribution.dto.datacenter.DataCenterDistributionConfigRequest;
import com.app.datadistribution.dto.datacenter.DataCenterDistributionConfigResponse;
import com.app.datadistribution.dto.datacenter.DataCenterDistributionLogResponse;
import com.app.datadistribution.dto.datacenter.DataCenterStageParticipantDTO;
import com.app.datadistribution.dto.datacenter.DataCenterStageUsersSummaryResponse;
import com.app.datadistribution.entity.DataCenterAuditHistory;
import com.app.datadistribution.entity.DataCenterDistributionLog;
import com.app.datadistribution.entity.DataCenterRecord;
import com.app.datadistribution.entity.DataCenterRecordAssignment;
import com.app.datadistribution.entity.DataCenterStageDistributionConfig;
import com.app.datadistribution.entity.DataCenterStageParticipant;
import com.app.datadistribution.entity.DataCenterUserPermission;
import com.app.datadistribution.entity.Permission;
import com.app.datadistribution.entity.Role;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.enums.DataCenterAuditActionType;
import com.app.datadistribution.enums.DataCenterStage;
import com.app.datadistribution.enums.PermissionType;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.ResourcesNotFoundException;
import com.app.datadistribution.exception.UnauthorizedException;
import com.app.datadistribution.repository.DataCenterAuditHistoryRepository;
import com.app.datadistribution.repository.DataCenterDistributionLogRepository;
import com.app.datadistribution.repository.DataCenterRecordAssignmentRepository;
import com.app.datadistribution.repository.DataCenterRecordRepository;
import com.app.datadistribution.repository.DataCenterStageDistributionConfigRepository;
import com.app.datadistribution.repository.DataCenterStageParticipantRepository;
import com.app.datadistribution.repository.DataCenterUserPermissionRepository;
import com.app.datadistribution.repository.UserRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class DataCenterDistributionService {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final int DEFAULT_MAX_WORKLOAD = 50;

    private static final List<String> COLLECTION_STAGE_PERMISSIONS = List.of(
            PermissionType.DATA_CENTER_DASHBOARD_VIEW.name(),
            PermissionType.DATA_CENTER_VIEW_COLLECTION_STATS.name(),
            PermissionType.DATA_CENTER_VIEW_COLLECTED.name(),
            PermissionType.DATA_CENTER_CREATE_COLLECTED.name(),
            PermissionType.DATA_CENTER_UPDATE_COLLECTED.name(),
            PermissionType.DATA_CENTER_BULK_UPLOAD.name(),
            PermissionType.DC_FIELD_FULL_NAME_READ.name(),
            PermissionType.DC_FIELD_FULL_NAME_WRITE.name(),
            PermissionType.DC_FIELD_STUDENT_PHONE_READ.name(),
            PermissionType.DC_FIELD_STUDENT_PHONE_WRITE.name(),
            PermissionType.DC_FIELD_COLLECTION_SOURCE_READ.name(),
            PermissionType.DC_FIELD_COLLECTION_SOURCE_WRITE.name(),
            PermissionType.DC_FIELD_STREAM_READ.name(),
            PermissionType.DC_FIELD_STREAM_WRITE.name()
    );

    private static final List<String> VALIDATION_STAGE_PERMISSIONS = List.of(
            PermissionType.DATA_CENTER_DASHBOARD_VIEW.name(),
            PermissionType.DATA_CENTER_VIEW_VALIDATION_STATS.name(),
            PermissionType.DATA_CENTER_VIEW_VALIDATION_QUEUE.name(),
            PermissionType.DATA_CENTER_UPDATE_VALIDATION_DATA.name(),
            PermissionType.DATA_CENTER_MARK_VALIDATED.name(),
            PermissionType.DATA_CENTER_MARK_WRONG_NUMBER.name(),
            PermissionType.DATA_CENTER_MARK_BAD.name(),
            PermissionType.DC_FIELD_FULL_NAME_READ.name(),
            PermissionType.DC_FIELD_FULL_NAME_WRITE.name(),
            PermissionType.DC_FIELD_STUDENT_PHONE_READ.name(),
            PermissionType.DC_FIELD_STUDENT_PHONE_WRITE.name(),
            PermissionType.DC_FIELD_CITY_READ.name(),
            PermissionType.DC_FIELD_CITY_WRITE.name(),
            PermissionType.DC_FIELD_STATE_READ.name(),
            PermissionType.DC_FIELD_STATE_WRITE.name(),
            PermissionType.DC_FIELD_STREAM_READ.name(),
            PermissionType.DC_FIELD_STREAM_WRITE.name(),
            PermissionType.DC_FIELD_BOARD_READ.name(),
            PermissionType.DC_FIELD_BOARD_WRITE.name(),
            PermissionType.DC_FIELD_SCHOOL_READ.name(),
            PermissionType.DC_FIELD_SCHOOL_WRITE.name(),
            PermissionType.DC_FIELD_COLLECTION_SOURCE_READ.name(),
            PermissionType.DC_FIELD_VALIDATION_REMARKS_READ.name(),
            PermissionType.DC_FIELD_VALIDATION_REMARKS_WRITE.name()
    );

    private static final List<String> COMMUNITY_STAGE_PERMISSIONS = List.of(
            PermissionType.DATA_CENTER_DASHBOARD_VIEW.name(),
            PermissionType.DATA_CENTER_VIEW_COMMUNITY_STATS.name(),
            PermissionType.DATA_CENTER_VIEW_COMMUNITY.name(),
            PermissionType.DATA_CENTER_UPDATE_COMMUNITY_DATA.name(),
            PermissionType.DATA_CENTER_MARK_COMMUNITY.name(),
            PermissionType.DC_FIELD_FULL_NAME_READ.name(),
            PermissionType.DC_FIELD_FULL_NAME_WRITE.name(),
            PermissionType.DC_FIELD_STUDENT_PHONE_READ.name(),
            PermissionType.DC_FIELD_STUDENT_PHONE_WRITE.name(),
            PermissionType.DC_FIELD_PARENT_PHONE_READ.name(),
            PermissionType.DC_FIELD_PARENT_PHONE_WRITE.name(),
            PermissionType.DC_FIELD_ALTERNATE_PHONE_READ.name(),
            PermissionType.DC_FIELD_ALTERNATE_PHONE_WRITE.name(),
            PermissionType.DC_FIELD_EMAIL_READ.name(),
            PermissionType.DC_FIELD_EMAIL_WRITE.name(),
            PermissionType.DC_FIELD_CITY_READ.name(),
            PermissionType.DC_FIELD_CITY_WRITE.name(),
            PermissionType.DC_FIELD_STATE_READ.name(),
            PermissionType.DC_FIELD_STATE_WRITE.name(),
            PermissionType.DC_FIELD_COUNTRY_READ.name(),
            PermissionType.DC_FIELD_COUNTRY_WRITE.name(),
            PermissionType.DC_FIELD_ADDRESS_READ.name(),
            PermissionType.DC_FIELD_ADDRESS_WRITE.name(),
            PermissionType.DC_FIELD_PREFERRED_LOCATION_READ.name(),
            PermissionType.DC_FIELD_PREFERRED_LOCATION_WRITE.name(),
            PermissionType.DC_FIELD_PERSONAL_DETAILS_READ.name(),
            PermissionType.DC_FIELD_PERSONAL_DETAILS_WRITE.name(),
            PermissionType.DC_FIELD_GRADE_READ.name(),
            PermissionType.DC_FIELD_GRADE_WRITE.name(),
            PermissionType.DC_FIELD_BOARD_READ.name(),
            PermissionType.DC_FIELD_BOARD_WRITE.name(),
            PermissionType.DC_FIELD_STREAM_READ.name(),
            PermissionType.DC_FIELD_STREAM_WRITE.name(),
            PermissionType.DC_FIELD_SCHOOL_READ.name(),
            PermissionType.DC_FIELD_SCHOOL_WRITE.name(),
            PermissionType.DC_FIELD_COURSE_TYPE_READ.name(),
            PermissionType.DC_FIELD_COURSE_TYPE_WRITE.name(),
            PermissionType.DC_FIELD_COURSE_READ.name(),
            PermissionType.DC_FIELD_COURSE_WRITE.name(),
            PermissionType.DC_FIELD_INTERESTED_COURSES_READ.name(),
            PermissionType.DC_FIELD_INTERESTED_COURSES_WRITE.name(),
            PermissionType.DC_FIELD_PROGRAM_READ.name(),
            PermissionType.DC_FIELD_PROGRAM_WRITE.name(),
            PermissionType.DC_FIELD_SPECIALIZATION_READ.name(),
            PermissionType.DC_FIELD_SPECIALIZATION_WRITE.name(),
            PermissionType.DC_FIELD_ACADEMIC_DETAILS_READ.name(),
            PermissionType.DC_FIELD_ACADEMIC_DETAILS_WRITE.name(),
            PermissionType.DC_FIELD_COLLECTION_SOURCE_READ.name(),
            PermissionType.DC_FIELD_VALIDATION_REMARKS_READ.name(),
            PermissionType.DC_FIELD_COMMUNITY_REMARKS_READ.name(),
            PermissionType.DC_FIELD_COMMUNITY_REMARKS_WRITE.name(),
            PermissionType.DC_FIELD_FOLLOW_UP_READ.name(),
            PermissionType.DC_FIELD_FOLLOW_UP_WRITE.name()
    );

    private final DataCenterStageDistributionConfigRepository distributionConfigRepository;
    private final DataCenterStageParticipantRepository participantRepository;
    private final DataCenterDistributionLogRepository distributionLogRepository;
    private final DataCenterRecordRepository recordRepository;
    private final DataCenterRecordAssignmentRepository assignmentRepository;
    private final DataCenterAuditHistoryRepository auditHistoryRepository;
    private final DataCenterUserPermissionRepository userPermissionRepository;
    private final UserRepository userRepository;
    private final DataCenterAccessService accessService;

    public List<String> getStagePermissionBundle(DataCenterStage stage) {
        if (stage == null) return Collections.emptyList();
        return switch (stage) {
            case COLLECTED -> COLLECTION_STAGE_PERMISSIONS;
            case VALIDATION -> VALIDATION_STAGE_PERMISSIONS;
            case COMMUNITY -> COMMUNITY_STAGE_PERMISSIONS;
        };
    }

    // ==================== ROUND-ROBIN DISTRIBUTION ====================

    @Transactional(rollbackFor = Exception.class)
    public User distributeForValidationIfEnabled(DataCenterRecord record, String triggerEvent, User actor) {
        return distributeForStage(record, DataCenterStage.VALIDATION, triggerEvent, actor);
    }

    @Transactional(rollbackFor = Exception.class)
    public User distributeForCommunityIfEnabled(DataCenterRecord record, String triggerEvent, User actor) {
        return distributeForStage(record, DataCenterStage.COMMUNITY, triggerEvent, actor);
    }

    private User distributeForStage(
            DataCenterRecord record,
            DataCenterStage targetStage,
            String triggerEvent,
            User actor) {
        if (record == null || targetStage == null || targetStage == DataCenterStage.COLLECTED) {
            return null;
        }

        Optional<DataCenterStageDistributionConfig> optConfig = distributionConfigRepository
                .findByStageForUpdate(targetStage)
                .or(() -> distributionConfigRepository.findByStageAndIsDeletedFalse(targetStage));

        if (optConfig.isEmpty()) {
            return null;
        }
        DataCenterStageDistributionConfig config = optConfig.get();

        if (!config.isEnabled()) {
            if (record.getId() != null) {
                distributionLogRepository.save(DataCenterDistributionLog.builder()
                        .record(record)
                        .recordCode(record.getRecordCode())
                        .stage(targetStage)
                        .configId(config.getId())
                        .configVersion(config.getConfigVersion())
                        .triggerEvent(triggerEvent)
                        .attemptTimestamp(LocalDateTime.now())
                        .cursorBefore(config.getRoundRobinCursor())
                        .cursorAfter(config.getRoundRobinCursor())
                        .result("SKIPPED_DISABLED")
                        .maxConfiguredWorkload(config.getMaxActiveAssignments())
                        .failureReason("Round-robin distribution is disabled for stage " + targetStage.name())
                        .build());
            }
            return null;
        }

        List<DataCenterStageParticipant> participants = participantRepository
                .findByStageAndIsDeletedFalseOrderBySortOrderAscCreatedAtAsc(targetStage);

        int maxLimit = config.getMaxActiveAssignments() != null && config.getMaxActiveAssignments() > 0
                ? config.getMaxActiveAssignments()
                : DEFAULT_MAX_WORKLOAD;

        int cursorBefore = config.getRoundRobinCursor() != null ? Math.max(0, config.getRoundRobinCursor()) : 0;

        if (participants == null || participants.isEmpty()) {
            record.setCurrentAssignedUser(null);
            if (record.getId() != null) {
                distributionLogRepository.save(DataCenterDistributionLog.builder()
                        .record(record)
                        .recordCode(record.getRecordCode())
                        .stage(targetStage)
                        .configId(config.getId())
                        .configVersion(config.getConfigVersion())
                        .triggerEvent(triggerEvent)
                        .attemptTimestamp(LocalDateTime.now())
                        .cursorBefore(cursorBefore)
                        .cursorAfter(cursorBefore)
                        .result("UNASSIGNED")
                        .maxConfiguredWorkload(maxLimit)
                        .failureReason("No active participants configured for " + targetStage.name() + " round-robin distribution")
                        .build());
            }
            return null;
        }

        int n = participants.size();
        int startIdx = cursorBefore % n;
        List<Map<String, Object>> skippedUsers = new ArrayList<>();
        User selectedUser = null;
        int chosenIdx = -1;
        int selectedWorkload = 0;

        for (int offset = 0; offset < n; offset++) {
            int idx = (startIdx + offset) % n;
            DataCenterStageParticipant participant = participants.get(idx);
            User candidate = participant.getUser();

            if (!participant.isActive()) {
                skippedUsers.add(skipInfo(candidate, null, maxLimit, "PARTICIPANT_DISABLED"));
                continue;
            }
            if (candidate == null || candidate.isDeleted() || !candidate.isActive()) {
                skippedUsers.add(skipInfo(candidate, null, maxLimit, "USER_INACTIVE_OR_DELETED"));
                continue;
            }
            if (!hasRequiredStagePermission(candidate, targetStage)) {
                skippedUsers.add(skipInfo(candidate, null, maxLimit, "MISSING_STAGE_PERMISSION"));
                continue;
            }

            long activeWorkload = countActiveWorkload(candidate.getId(), targetStage);
            if (activeWorkload >= maxLimit) {
                skippedUsers.add(skipInfo(candidate, (int) activeWorkload, maxLimit,
                        "MAX_WORKLOAD_REACHED (" + activeWorkload + "/" + maxLimit + ")"));
                continue;
            }

            selectedUser = candidate;
            chosenIdx = idx;
            selectedWorkload = (int) activeWorkload;
            break;
        }

        if (selectedUser != null) {
            User prevOwner = record.getCurrentAssignedUser();
            int cursorAfter = (chosenIdx + 1) % n;
            record.setCurrentAssignedUser(selectedUser);
            recordRepository.save(record);

            config.setRoundRobinCursor(cursorAfter);
            config.setLastAssignedUser(selectedUser);
            config.setLastAssignedAt(LocalDateTime.now());
            distributionConfigRepository.save(config);

            assignmentRepository.save(DataCenterRecordAssignment.builder()
                    .record(record)
                    .stage(targetStage)
                    .previousOwnerUser(prevOwner)
                    .newOwnerUser(selectedUser)
                    .assignedByUser(actor)
                    .remarks("Auto-distributed via Round-Robin (Config v" + config.getConfigVersion()
                            + ", trigger=" + triggerEvent + ")")
                    .assignedAt(LocalDateTime.now())
                    .build());

            if (record.getId() != null) {
                auditHistoryRepository.save(DataCenterAuditHistory.builder()
                        .record(record)
                        .actionType(DataCenterAuditActionType.AUTO_DISTRIBUTED)
                        .actorUser(actor)
                        .actorUsername(actor != null ? actor.getUsername() : "SYSTEM")
                        .details("Auto-distributed for " + targetStage.name() + " to " + selectedUser.getUsername()
                                + " (workload " + (selectedWorkload + 1) + "/" + maxLimit
                                + ", cursor " + startIdx + " -> " + cursorAfter + ")")
                        .actionAt(LocalDateTime.now())
                        .build());

                distributionLogRepository.save(DataCenterDistributionLog.builder()
                        .record(record)
                        .recordCode(record.getRecordCode())
                        .stage(targetStage)
                        .configId(config.getId())
                        .configVersion(config.getConfigVersion())
                        .triggerEvent(triggerEvent)
                        .attemptTimestamp(LocalDateTime.now())
                        .cursorBefore(startIdx)
                        .cursorAfter(cursorAfter)
                        .selectedUser(selectedUser)
                        .selectedUsername(selectedUser.getUsername())
                        .result("ASSIGNED")
                        .userWorkloadAtAttempt(selectedWorkload)
                        .maxConfiguredWorkload(maxLimit)
                        .skippedUsersJson(toJson(skippedUsers))
                        .build());
            }
            return selectedUser;
        } else {
            record.setCurrentAssignedUser(null);
            recordRepository.save(record);
            if (record.getId() != null) {
                distributionLogRepository.save(DataCenterDistributionLog.builder()
                        .record(record)
                        .recordCode(record.getRecordCode())
                        .stage(targetStage)
                        .configId(config.getId())
                        .configVersion(config.getConfigVersion())
                        .triggerEvent(triggerEvent)
                        .attemptTimestamp(LocalDateTime.now())
                        .cursorBefore(startIdx)
                        .cursorAfter(startIdx)
                        .result("UNASSIGNED")
                        .maxConfiguredWorkload(maxLimit)
                        .skippedUsersJson(toJson(skippedUsers))
                        .failureReason("No eligible active participants available (inactive, missing stage permission, or at max workload " + maxLimit + ")")
                        .build());
            }
            return null;
        }
    }

    public boolean hasRequiredStagePermission(User user, DataCenterStage stage) {
        if (user == null || stage == null) return false;
        Set<String> perms = accessService.getEffectivePermissionsForUser(user);
        return switch (stage) {
            case COLLECTED -> perms.contains(PermissionType.DATA_CENTER_CREATE_COLLECTED.name())
                    || perms.contains(PermissionType.DATA_CENTER_VIEW_COLLECTED.name());
            case VALIDATION -> perms.contains(PermissionType.DATA_CENTER_VIEW_VALIDATION_QUEUE.name());
            case COMMUNITY -> perms.contains(PermissionType.DATA_CENTER_VIEW_COMMUNITY.name());
        };
    }

    public long countActiveWorkload(UUID userId, DataCenterStage stage) {
        if (userId == null || stage == null) return 0L;
        if (stage == DataCenterStage.VALIDATION) {
            return recordRepository.countActiveValidationWorkloadByUserId(userId);
        }
        if (stage == DataCenterStage.COMMUNITY) {
            return recordRepository.countActiveCommunityWorkloadByUserId(userId);
        }
        return 0L;
    }

    // ==================== ADMIN CONFIGURATION & STAGE USER PERMISSIONS ====================

    @Transactional(readOnly = true)
    public DataCenterDistributionConfigResponse getDistributionConfig(DataCenterStage stage)
            throws BadRequestException, UnauthorizedException {
        accessService.getCurrentUser();
        accessService.requireAnyPermission(
                PermissionType.DATA_CENTER_MANAGE_DISTRIBUTION,
                PermissionType.DATA_CENTER_MANAGE_CONFIGURATION,
                PermissionType.DATA_CENTER_VIEW_ALL);

        validateDistributableStage(stage);
        DataCenterStageDistributionConfig config = distributionConfigRepository
                .findByStageAndIsDeletedFalse(stage)
                .orElseGet(() -> DataCenterStageDistributionConfig.builder()
                        .stage(stage)
                        .enabled(false)
                        .maxActiveAssignments(DEFAULT_MAX_WORKLOAD)
                        .roundRobinCursor(0)
                        .configVersion(1L)
                        .build());

        List<DataCenterStageParticipantDTO> participants = participantRepository
                .findByStageAndIsDeletedFalseOrderBySortOrderAscCreatedAtAsc(stage)
                .stream()
                .map(this::toParticipantDto)
                .toList();

        return DataCenterDistributionConfigResponse.builder()
                .id(config.getId())
                .stage(stage)
                .enabled(config.isEnabled())
                .maxActiveAssignments(config.getMaxActiveAssignments())
                .roundRobinCursor(config.getRoundRobinCursor())
                .lastAssignedUserId(config.getLastAssignedUser() != null ? config.getLastAssignedUser().getId() : null)
                .lastAssignedUsername(config.getLastAssignedUser() != null ? config.getLastAssignedUser().getUsername() : null)
                .lastAssignedAt(config.getLastAssignedAt())
                .configVersion(config.getConfigVersion())
                .participants(participants)
                .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public DataCenterDistributionConfigResponse updateDistributionConfig(
            DataCenterStage stage,
            DataCenterDistributionConfigRequest request) throws BadRequestException, UnauthorizedException {
        User actor = accessService.getCurrentUser();
        accessService.requireAnyPermission(
                PermissionType.DATA_CENTER_MANAGE_DISTRIBUTION,
                PermissionType.DATA_CENTER_MANAGE_CONFIGURATION);

        validateDistributableStage(stage);
        if (request == null) {
            throw new BadRequestException("Distribution configuration payload is required.");
        }
        int maxLimit = request.getMaxActiveAssignments() != null ? request.getMaxActiveAssignments() : DEFAULT_MAX_WORKLOAD;
        if (maxLimit < 1) {
            throw new BadRequestException("Max active assignments per user must be at least 1.");
        }

        DataCenterStageDistributionConfig config = distributionConfigRepository
                .findByStageForUpdate(stage)
                .or(() -> distributionConfigRepository.findByStageAndIsDeletedFalse(stage))
                .orElseGet(() -> {
                    DataCenterStageDistributionConfig created = DataCenterStageDistributionConfig.builder()
                            .stage(stage)
                            .enabled(false)
                            .maxActiveAssignments(maxLimit)
                            .roundRobinCursor(0)
                            .configVersion(0L)
                            .build();
                    created.setCreatedBy(actor.getUsername());
                    return created;
                });

        config.setEnabled(Boolean.TRUE.equals(request.getEnabled()));
        config.setMaxActiveAssignments(maxLimit);
        config.setConfigVersion((config.getConfigVersion() != null ? config.getConfigVersion() : 0L) + 1L);
        config.setUpdatedBy(actor.getUsername());

        if (request.getParticipants() != null) {
            syncStageParticipants(stage, request.getParticipants(), actor);
        }

        List<DataCenterStageParticipant> activeParticipants = participantRepository
                .findByStageAndIsDeletedFalseOrderBySortOrderAscCreatedAtAsc(stage);
        if (activeParticipants.isEmpty()) {
            config.setRoundRobinCursor(0);
        } else if (config.getRoundRobinCursor() != null && config.getRoundRobinCursor() >= activeParticipants.size()) {
            config.setRoundRobinCursor(config.getRoundRobinCursor() % activeParticipants.size());
        }

        distributionConfigRepository.saveAndFlush(config);
        return getDistributionConfig(stage);
    }

    @Transactional(readOnly = true)
    public DataCenterStageUsersSummaryResponse getStageUsersSummary(DataCenterStage stage)
            throws BadRequestException, UnauthorizedException {
        accessService.getCurrentUser();
        accessService.requireAnyPermission(
                PermissionType.DATA_CENTER_MANAGE_DISTRIBUTION,
                PermissionType.DATA_CENTER_MANAGE_FIELD_PERMISSIONS,
                PermissionType.DATA_CENTER_MANAGE_CONFIGURATION,
                PermissionType.DATA_CENTER_VIEW_ALL);
        if (stage == null) {
            throw new BadRequestException("Stage is required.");
        }

        List<DataCenterStageParticipantDTO> participants = participantRepository
                .findByStageAndIsDeletedFalseOrderBySortOrderAscCreatedAtAsc(stage)
                .stream()
                .map(this::toParticipantDto)
                .toList();

        return DataCenterStageUsersSummaryResponse.builder()
                .stage(stage)
                .assignedUsers(participants)
                .stagePermissionBundle(getStagePermissionBundle(stage))
                .permissionSyncEvents(Collections.emptyList())
                .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public DataCenterStageUsersSummaryResponse updateStageUsers(DataCenterStage stage, List<UUID> userIds)
            throws BadRequestException, UnauthorizedException {
        User actor = accessService.getCurrentUser();
        accessService.requireAnyPermission(
                PermissionType.DATA_CENTER_MANAGE_DISTRIBUTION,
                PermissionType.DATA_CENTER_MANAGE_FIELD_PERMISSIONS,
                PermissionType.DATA_CENTER_MANAGE_CONFIGURATION);

        if (stage == null) {
            throw new BadRequestException("Stage is required.");
        }

        List<DataCenterDistributionConfigRequest.ParticipantItem> items = new ArrayList<>();
        if (userIds != null) {
            int order = 0;
            for (UUID uid : new LinkedHashSet<>(userIds)) {
                if (uid != null) {
                    items.add(DataCenterDistributionConfigRequest.ParticipantItem.builder()
                            .userId(uid)
                            .sortOrder(order++)
                            .active(true)
                            .build());
                }
            }
        }

        List<String> events = syncStageParticipants(stage, items, actor);
        List<DataCenterStageParticipantDTO> participants = participantRepository
                .findByStageAndIsDeletedFalseOrderBySortOrderAscCreatedAtAsc(stage)
                .stream()
                .map(this::toParticipantDto)
                .toList();

        return DataCenterStageUsersSummaryResponse.builder()
                .stage(stage)
                .assignedUsers(participants)
                .stagePermissionBundle(getStagePermissionBundle(stage))
                .permissionSyncEvents(events)
                .build();
    }

    private List<String> syncStageParticipants(
            DataCenterStage stage,
            List<DataCenterDistributionConfigRequest.ParticipantItem> items,
            User actor) throws BadRequestException {
        List<String> syncEvents = new ArrayList<>();

        Map<UUID, DataCenterDistributionConfigRequest.ParticipantItem> desiredMap = new LinkedHashMap<>();
        int fallbackOrder = 0;
        for (DataCenterDistributionConfigRequest.ParticipantItem item : items) {
            if (item == null || item.getUserId() == null) continue;
            if (item.getSortOrder() == null) {
                item.setSortOrder(fallbackOrder);
            }
            if (item.getActive() == null) {
                item.setActive(true);
            }
            desiredMap.put(item.getUserId(), item);
            fallbackOrder++;
        }

        List<DataCenterStageParticipant> existingActive = participantRepository
                .findByStageAndIsDeletedFalseOrderBySortOrderAscCreatedAtAsc(stage);
        Map<UUID, DataCenterStageParticipant> existingByUserId = new LinkedHashMap<>();
        for (DataCenterStageParticipant p : existingActive) {
            if (p.getUser() != null) {
                existingByUserId.put(p.getUser().getId(), p);
            }
        }

        // Remove users no longer in desired list and safely revoke auto-granted stage permissions
        for (DataCenterStageParticipant existing : existingActive) {
            UUID uid = existing.getUser() != null ? existing.getUser().getId() : null;
            if (uid != null && !desiredMap.containsKey(uid)) {
                existing.setDeleted(true);
                existing.setActive(false);
                existing.setUpdatedBy(actor.getUsername());
                participantRepository.save(existing);

                List<String> prevAuto = parseStringList(existing.getAutoPermissionsApplied());
                List<String> revoked = revokeAutoStagePermissionsIfUnused(existing.getUser(), stage, prevAuto, actor);
                syncEvents.add("Removed " + existing.getUser().getUsername() + " from " + stage.name()
                        + (revoked.isEmpty() ? " (retained role/other-stage permissions)" : " (revoked " + revoked.size() + " stage permissions)"));
            }
        }

        // Add or update desired participants and automatically sync stage permissions
        for (DataCenterDistributionConfigRequest.ParticipantItem item : desiredMap.values()) {
            User targetUser = userRepository.findById(item.getUserId())
                    .filter(u -> !u.isDeleted())
                    .orElseThrow(() -> new ResourcesNotFoundException("User not found: " + item.getUserId()));

            DataCenterStageParticipant participant = existingByUserId.get(targetUser.getId());
            if (participant == null) {
                participant = participantRepository.findByStageAndUserId(stage, targetUser.getId())
                        .orElseGet(() -> {
                            DataCenterStageParticipant created = DataCenterStageParticipant.builder()
                                    .stage(stage)
                                    .user(targetUser)
                                    .build();
                            created.setCreatedBy(actor.getUsername());
                            return created;
                        });
            }
            participant.setDeleted(false);
            participant.setActive(Boolean.TRUE.equals(item.getActive()));
            participant.setSortOrder(item.getSortOrder());
            participant.setUpdatedBy(actor.getUsername());

            if (participant.isActive()) {
                List<String> mergedApplied = grantMissingStagePermissions(targetUser, stage, parseStringList(participant.getAutoPermissionsApplied()), actor);
                participant.setAutoPermissionsApplied(toJson(mergedApplied));
                syncEvents.add("Configured " + targetUser.getUsername() + " in " + stage.name()
                        + " (stage permissions synced: " + mergedApplied.size() + " auto-grants)");
            } else {
                List<String> prevAuto = parseStringList(participant.getAutoPermissionsApplied());
                List<String> revoked = revokeAutoStagePermissionsIfUnused(targetUser, stage, prevAuto, actor);
                if (!revoked.isEmpty()) {
                    List<String> remaining = new ArrayList<>(prevAuto);
                    remaining.removeAll(revoked);
                    participant.setAutoPermissionsApplied(toJson(remaining));
                }
                syncEvents.add("Paused " + targetUser.getUsername() + " in " + stage.name());
            }

            participantRepository.save(participant);
        }

        return syncEvents;
    }

    /**
     * Grants strictly stage-scoped permissions missing from the user's effective permissions.
     * Never grants Admin (`DATA_CENTER_VIEW_ALL`, `ADMIN`) or Lead Management permissions.
     */
    private List<String> grantMissingStagePermissions(
            User user,
            DataCenterStage stage,
            List<String> previouslyAutoApplied,
            User actor) {
        Set<String> appliedSet = new LinkedHashSet<>(previouslyAutoApplied != null ? previouslyAutoApplied : Collections.emptyList());
        Set<String> rolePerms = getRoleOnlyPermissions(user);
        List<String> stageBundle = getStagePermissionBundle(stage);

        for (String perm : stageBundle) {
            Optional<DataCenterUserPermission> existingOv = userPermissionRepository
                    .findByUserIdAndPermissionNameIgnoreCase(user.getId(), perm);

            if (existingOv.isPresent()) {
                DataCenterUserPermission ov = existingOv.get();
                if (ov.isDeleted() || "REVOKE".equalsIgnoreCase(ov.getGrantType())) {
                    ov.setDeleted(false);
                    ov.setGrantType("GRANT");
                    ov.setUpdatedBy(actor.getUsername());
                    userPermissionRepository.save(ov);
                    appliedSet.add(perm);
                }
            } else if (!rolePerms.contains(perm)) {
                DataCenterUserPermission ov = DataCenterUserPermission.builder()
                        .user(user)
                        .permissionName(perm)
                        .grantType("GRANT")
                        .build();
                ov.setCreatedBy(actor.getUsername());
                ov.setUpdatedBy(actor.getUsername());
                userPermissionRepository.save(ov);
                appliedSet.add(perm);
            }
        }
        return new ArrayList<>(appliedSet);
    }

    /**
     * Safely revokes stage-scoped auto-grants only when neither an active Role nor another active
     * stage participation still requires that permission.
     */
    private List<String> revokeAutoStagePermissionsIfUnused(
            User user,
            DataCenterStage removedStage,
            List<String> previouslyAutoApplied,
            User actor) {
        if (user == null || previouslyAutoApplied == null || previouslyAutoApplied.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> retainedByRole = getRoleOnlyPermissions(user);
        Set<String> retainedByOtherStages = new LinkedHashSet<>();

        List<DataCenterStageParticipant> otherParticipations = participantRepository.findByUserIdAndIsDeletedFalse(user.getId());
        for (DataCenterStageParticipant other : otherParticipations) {
            if (other.isActive() && other.getStage() != removedStage) {
                retainedByOtherStages.addAll(getStagePermissionBundle(other.getStage()));
            }
        }

        List<String> revoked = new ArrayList<>();
        for (String perm : previouslyAutoApplied) {
            if (retainedByRole.contains(perm) || retainedByOtherStages.contains(perm)) {
                continue;
            }
            userPermissionRepository.findByUserIdAndPermissionNameIgnoreCaseAndIsDeletedFalse(user.getId(), perm)
                    .ifPresent(ov -> {
                        if ("GRANT".equalsIgnoreCase(ov.getGrantType())) {
                            ov.setDeleted(true);
                            ov.setUpdatedBy(actor.getUsername());
                            userPermissionRepository.save(ov);
                            revoked.add(perm);
                        }
                    });
        }
        if (!revoked.isEmpty()) {
            log.info("Auto-revoked {} unused {} permissions from user {}: {}",
                    revoked.size(), removedStage.name(), user.getUsername(), revoked);
        }
        return revoked;
    }

    private Set<String> getRoleOnlyPermissions(User user) {
        Set<String> perms = new LinkedHashSet<>();
        if (user == null || user.getRoles() == null) return perms;
        for (Role r : user.getRoles()) {
            if (r != null && r.isActive() && !r.isDeleted() && r.getPermissions() != null) {
                for (Permission p : r.getPermissions()) {
                    if (p != null && p.isActive() && !p.isDeleted() && p.getName() != null) {
                        perms.add(p.getName().trim().toUpperCase(Locale.ROOT));
                    }
                }
            }
        }
        return perms;
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<DataCenterDistributionLogResponse> getDistributionLogs(
            DataCenterStage stage,
            UUID recordId,
            int page,
            int size) throws UnauthorizedException {
        accessService.getCurrentUser();
        accessService.requireAnyPermission(
                PermissionType.DATA_CENTER_VIEW_DISTRIBUTION_LOGS,
                PermissionType.DATA_CENTER_MANAGE_DISTRIBUTION,
                PermissionType.DATA_CENTER_MANAGE_CONFIGURATION,
                PermissionType.DATA_CENTER_VIEW_ALL);

        PageRequest pr = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        Page<DataCenterDistributionLog> logsPage;
        if (recordId != null) {
            logsPage = distributionLogRepository.findByRecordIdAndIsDeletedFalseOrderByAttemptTimestampDesc(recordId, pr);
        } else if (stage != null) {
            logsPage = distributionLogRepository.findByStageAndIsDeletedFalseOrderByAttemptTimestampDesc(stage, pr);
        } else {
            logsPage = distributionLogRepository.findByIsDeletedFalseOrderByAttemptTimestampDesc(pr);
        }

        List<DataCenterDistributionLogResponse> content = logsPage.getContent().stream()
                .map(l -> DataCenterDistributionLogResponse.builder()
                        .id(l.getId())
                        .recordId(l.getRecord() != null ? l.getRecord().getId() : null)
                        .recordCode(l.getRecordCode())
                        .stage(l.getStage())
                        .configId(l.getConfigId())
                        .configVersion(l.getConfigVersion())
                        .triggerEvent(l.getTriggerEvent())
                        .attemptTimestamp(l.getAttemptTimestamp())
                        .cursorBefore(l.getCursorBefore())
                        .cursorAfter(l.getCursorAfter())
                        .selectedUserId(l.getSelectedUser() != null ? l.getSelectedUser().getId() : null)
                        .selectedUsername(l.getSelectedUsername())
                        .result(l.getResult())
                        .userWorkloadAtAttempt(l.getUserWorkloadAtAttempt())
                        .maxConfiguredWorkload(l.getMaxConfiguredWorkload())
                        .skippedUsersJson(l.getSkippedUsersJson())
                        .failureReason(l.getFailureReason())
                        .build())
                .toList();
        return PageResponseDTO.of(content, logsPage);
    }

    // ==================== HELPERS ====================

    private void validateDistributableStage(DataCenterStage stage) throws BadRequestException {
        if (stage != DataCenterStage.VALIDATION && stage != DataCenterStage.COMMUNITY) {
            throw new BadRequestException("Round-robin distribution applies only to VALIDATION or COMMUNITY stages.");
        }
    }

    private DataCenterStageParticipantDTO toParticipantDto(DataCenterStageParticipant p) {
        User u = p.getUser();
        String fullName = "";
        if (u != null) {
            String first = u.getFirstName() != null ? u.getFirstName().trim() : "";
            String last = u.getLastName() != null ? u.getLastName().trim() : "";
            fullName = (first + " " + last).trim();
            if (fullName.isEmpty()) fullName = u.getUsername();
        }
        long workload = u != null ? countActiveWorkload(u.getId(), p.getStage()) : 0L;
        boolean hasPerm = u != null && hasRequiredStagePermission(u, p.getStage());

        return DataCenterStageParticipantDTO.builder()
                .id(p.getId())
                .stage(p.getStage())
                .userId(u != null ? u.getId() : null)
                .username(u != null ? u.getUsername() : null)
                .fullName(fullName)
                .email(u != null ? u.getEmail() : null)
                .userAccountActive(u != null && !u.isDeleted() && u.isActive())
                .participantActive(p.isActive())
                .sortOrder(p.getSortOrder())
                .activeWorkloadCount(workload)
                .hasStagePermission(hasPerm)
                .autoPermissionsApplied(parseStringList(p.getAutoPermissionsApplied()))
                .build();
    }

    private Map<String, Object> skipInfo(User u, Integer workload, int maxLimit, String reason) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", u != null ? u.getId() : null);
        m.put("username", u != null ? u.getUsername() : "unknown");
        m.put("workload", workload);
        m.put("maxLimit", maxLimit);
        m.put("reason", reason);
        return m;
    }

    private List<String> parseStringList(String json) {
        if (json == null || json.isBlank()) return Collections.emptyList();
        try {
            return OBJECT_MAPPER.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    private String toJson(Object obj) {
        try {
            return OBJECT_MAPPER.writeValueAsString(obj);
        } catch (Exception e) {
            return null;
        }
    }
}
