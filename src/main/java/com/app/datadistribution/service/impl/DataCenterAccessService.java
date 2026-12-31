package com.app.datadistribution.service.impl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.app.datadistribution.dto.datacenter.DataCenterAccessSummaryResponse;
import com.app.datadistribution.dto.datacenter.DataCenterBulkUserPermissionOverrideRequest;
import com.app.datadistribution.dto.datacenter.DataCenterStageFieldConfigDTO;
import com.app.datadistribution.dto.datacenter.DataCenterUserAccessSummaryRow;
import com.app.datadistribution.dto.datacenter.DataCenterUserPermissionOverrideRequest;
import com.app.datadistribution.entity.DataCenterRecord;
import com.app.datadistribution.entity.DataCenterStageFieldConfig;
import com.app.datadistribution.entity.DataCenterUserPermission;
import com.app.datadistribution.entity.Permission;
import com.app.datadistribution.entity.Role;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.enums.DataCenterCommunityStatus;
import com.app.datadistribution.enums.DataCenterStage;
import com.app.datadistribution.enums.DataCenterValidationStatus;
import com.app.datadistribution.enums.PermissionType;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.ResourcesNotFoundException;
import com.app.datadistribution.exception.UnauthorizedException;
import com.app.datadistribution.repository.DataCenterStageFieldConfigRepository;
import com.app.datadistribution.repository.DataCenterUserPermissionRepository;
import com.app.datadistribution.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class DataCenterAccessService {

    private final UserRepository userRepository;
    private final DataCenterStageFieldConfigRepository stageFieldConfigRepository;
    private final DataCenterUserPermissionRepository userPermissionRepository;

    @Autowired(required = false)
    private DataCenterFieldSecurityService fieldSecurityService;

    public void setFieldSecurityService(DataCenterFieldSecurityService fieldSecurityService) {
        this.fieldSecurityService = fieldSecurityService;
    }

    public User getCurrentUser() throws UnauthorizedException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            throw new UnauthorizedException("Authentication is required to access Data Center.");
        }
        return userRepository.findByUsername(auth.getName())
                .filter(u -> !u.isDeleted() && u.isActive())
                .orElseThrow(() -> new UnauthorizedException("Authenticated user account is unavailable."));
    }

    public Set<String> getCurrentEffectiveAuthorities() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return Collections.emptySet();
        }
        Set<String> authorities = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(a -> a.toUpperCase(Locale.ROOT))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        // Merge live user-specific Data Center overrides so revocations/grants apply immediately even before re-login
        userRepository.findByUsername(auth.getName())
                .filter(u -> !u.isDeleted())
                .ifPresent(user -> applyUserOverrides(user.getId(), authorities));

        return authorities;
    }

    public Set<String> getEffectivePermissionsForUser(User user) {
        if (user == null) {
            return Collections.emptySet();
        }
        Set<String> effective = new LinkedHashSet<>();
        if (user.getRoles() != null) {
            for (Role r : user.getRoles()) {
                if (r != null && r.isActive() && !r.isDeleted()) {
                    String roleName = "ROLE_" + r.getName().trim().toUpperCase(Locale.ROOT);
                    effective.add(roleName);
                    if (r.getPermissions() != null) {
                        for (Permission p : r.getPermissions()) {
                            if (p != null && p.isActive() && !p.isDeleted() && p.getName() != null) {
                                effective.add(p.getName().trim().toUpperCase(Locale.ROOT));
                            }
                        }
                    }
                }
            }
        }
        applyUserOverrides(user.getId(), effective);
        return effective;
    }

    private void applyUserOverrides(UUID userId, Set<String> authorities) {
        if (userId == null) return;
        List<DataCenterUserPermission> overrides = userPermissionRepository.findByUserIdAndIsDeletedFalse(userId);
        if (overrides == null) return;
        for (DataCenterUserPermission ov : overrides) {
            if (ov.getPermissionName() == null || ov.getPermissionName().isBlank()) continue;
            String perm = ov.getPermissionName().trim().toUpperCase(Locale.ROOT);
            if ("REVOKE".equalsIgnoreCase(ov.getGrantType())) {
                authorities.remove(perm);
            } else if ("GRANT".equalsIgnoreCase(ov.getGrantType())) {
                authorities.add(perm);
            }
        }
    }

    public boolean isAdminOrViewAll(Set<String> authorities) {
        return authorities.contains("ROLE_SUPER_ADMIN")
                || authorities.contains("ROLE_ADMIN")
                || authorities.contains("SUPER_ADMIN")
                || authorities.contains("ADMIN")
                || authorities.contains(PermissionType.DATA_CENTER_VIEW_ALL.name());
    }

    public boolean isSystemAdmin(Set<String> authorities) {
        return authorities.contains("ROLE_SUPER_ADMIN")
                || authorities.contains("ROLE_ADMIN")
                || authorities.contains("SUPER_ADMIN")
                || authorities.contains("ADMIN");
    }

    public boolean hasPermission(PermissionType permissionType) {
        Set<String> authorities = getCurrentEffectiveAuthorities();
        if (isSystemAdmin(authorities)) {
            return true;
        }
        return authorities.contains(permissionType.name());
    }

    public void requirePermission(PermissionType permissionType) throws UnauthorizedException {
        if (!hasPermission(permissionType)) {
            throw new UnauthorizedException("Access denied. Missing required permission: " + permissionType.name());
        }
    }

    public void requireAnyPermission(PermissionType... permissionTypes) throws UnauthorizedException {
        Set<String> authorities = getCurrentEffectiveAuthorities();
        if (isSystemAdmin(authorities)) {
            return;
        }
        for (PermissionType pt : permissionTypes) {
            if (authorities.contains(pt.name())) {
                return;
            }
        }
        throw new UnauthorizedException("Access denied to Data Center resource.");
    }

    /**
     * Strictly enforces stage boundaries and per-collector ownership rules so earlier/later stage users
     * never view unauthorized stage records via direct ID lookup or stage spoofing.
     */
    public void validateRecordReadAccess(DataCenterRecord record, User currentUser, Set<String> authorities)
            throws UnauthorizedException {
        if (record == null) {
            return;
        }
        if (isAdminOrViewAll(authorities)) {
            return;
        }

        DataCenterStage stage = record.getCurrentStage();
        boolean canViewCollected = authorities.contains(PermissionType.DATA_CENTER_VIEW_COLLECTED.name());
        boolean canViewValidation = authorities.contains(PermissionType.DATA_CENTER_VIEW_VALIDATION_QUEUE.name());
        boolean canViewCommunity = authorities.contains(PermissionType.DATA_CENTER_VIEW_COMMUNITY.name());

        if (stage == DataCenterStage.COLLECTED) {
            boolean ownsCollected = canViewCollected
                    && record.getCollectedByUser() != null
                    && record.getCollectedByUser().getId().equals(currentUser.getId());
            boolean assignedValidator = canViewValidation
                    && record.getCurrentAssignedUser() != null
                    && record.getCurrentAssignedUser().getId().equals(currentUser.getId());
            if (ownsCollected || assignedValidator) {
                return;
            }
            if (canViewCollected || canViewValidation) {
                throw new UnauthorizedException("You can only view Collected/Validation records collected by or assigned to you.");
            }
            throw new UnauthorizedException("Community users are not authorized to view raw Collected records.");
        }

        if (stage == DataCenterStage.VALIDATION) {
            if (canViewValidation
                    && record.getCurrentAssignedUser() != null
                    && record.getCurrentAssignedUser().getId().equals(currentUser.getId())) {
                return;
            }
            throw new UnauthorizedException("You are only authorized to view Validation-stage records assigned to you.");
        }

        if (stage == DataCenterStage.COMMUNITY) {
            if (canViewCommunity
                    && record.getValidationStatus() == DataCenterValidationStatus.VALIDATED
                    && record.getCommunityStatus() != DataCenterCommunityStatus.NOT_STARTED
                    && record.getCurrentAssignedUser() != null
                    && record.getCurrentAssignedUser().getId().equals(currentUser.getId())) {
                return;
            }
            throw new UnauthorizedException("You are only authorized to view Community-stage student records assigned to you.");
        }

        throw new UnauthorizedException("Access denied to Data Center record.");
    }

    @Transactional(readOnly = true)
    public DataCenterAccessSummaryResponse getCurrentUserAccessSummary() throws UnauthorizedException {
        User currentUser = getCurrentUser();
        Set<String> effective = getCurrentEffectiveAuthorities();
        boolean isAdmin = isSystemAdmin(effective);

        Map<String, Boolean> readable = new HashMap<>();
        Map<String, Boolean> writable = new HashMap<>();
        if (fieldSecurityService != null) {
            readable = fieldSecurityService.computeReadableFieldMap(effective);
            writable = fieldSecurityService.computeWritableFieldMap(effective);
        }

        List<DataCenterStageFieldConfigDTO> configs = stageFieldConfigRepository
                .findByIsDeletedFalseOrderByStageAscDisplayOrderAsc()
                .stream()
                .map(this::toConfigDto)
                .toList();

        return DataCenterAccessSummaryResponse.builder()
                .userId(currentUser.getId())
                .username(currentUser.getUsername())
                .adminAccess(isAdmin)
                .effectivePermissions(effective)
                .readableFields(readable)
                .writableFields(writable)
                .stageFieldConfigs(configs)
                .build();
    }

    @Transactional(readOnly = true)
    public List<DataCenterUserPermissionOverrideRequest.PermissionOverrideItem> getUserPermissionOverrides(UUID userId) {
        return userPermissionRepository.findByUserIdAndIsDeletedFalse(userId).stream()
                .map(ov -> DataCenterUserPermissionOverrideRequest.PermissionOverrideItem.builder()
                        .permissionName(ov.getPermissionName())
                        .grantType(ov.getGrantType())
                        .build())
                .toList();
    }

    private static final List<String> ALL_DATA_CENTER_PERMISSION_NAMES = Arrays.stream(PermissionType.values())
            .map(Enum::name)
            .filter(name -> name.startsWith("DATA_CENTER_") || name.startsWith("DC_FIELD_"))
            .toList();

    @Transactional(readOnly = true)
    public List<DataCenterUserAccessSummaryRow> getAllUsersPermissionSummary() {
        List<User> users = userRepository.findAllNonDeletedWithRoles();
        Map<UUID, List<DataCenterUserPermission>> overridesByUser = userPermissionRepository.findByIsDeletedFalse()
                .stream()
                .filter(ov -> ov.getUser() != null && ov.getUser().getId() != null)
                .collect(Collectors.groupingBy(ov -> ov.getUser().getId()));

        int total = ALL_DATA_CENTER_PERMISSION_NAMES.size();
        Set<String> dcPermSet = Set.copyOf(ALL_DATA_CENTER_PERMISSION_NAMES);

        List<DataCenterUserAccessSummaryRow> rows = new ArrayList<>(users.size());
        for (User u : users) {
            Set<String> effective = getEffectivePermissionsForUserFromCache(u, overridesByUser.getOrDefault(u.getId(), Collections.emptyList()));
            boolean adminRole = isSystemAdmin(effective);

            List<DataCenterUserPermission> userOverrides = overridesByUser.getOrDefault(u.getId(), Collections.emptyList());
            int explicitGrants = 0;
            int explicitRevokes = 0;
            for (DataCenterUserPermission ov : userOverrides) {
                if ("GRANT".equalsIgnoreCase(ov.getGrantType())) explicitGrants++;
                else if ("REVOKE".equalsIgnoreCase(ov.getGrantType())) explicitRevokes++;
            }

            int effectiveGranted;
            if (adminRole && explicitRevokes == 0) {
                effectiveGranted = total;
            } else {
                effectiveGranted = (int) effective.stream().filter(dcPermSet::contains).count();
            }

            String status;
            if (total > 0 && effectiveGranted >= total) {
                status = "ALL_GRANTED";
            } else if (effectiveGranted > 0 || explicitGrants > 0) {
                status = "PARTIALLY_GRANTED";
            } else {
                status = "NO_GRANTS";
            }

            String roleNames = u.getRoles() != null
                    ? u.getRoles().stream()
                        .filter(r -> r != null && !r.isDeleted())
                        .map(Role::getName)
                        .collect(Collectors.joining(", "))
                    : "";
            String fullName = ((u.getFirstName() != null ? u.getFirstName() : "") + " "
                    + (u.getLastName() != null ? u.getLastName() : "")).trim();

            rows.add(DataCenterUserAccessSummaryRow.builder()
                    .userId(u.getId())
                    .fullName(fullName.isBlank() ? u.getUsername() : fullName)
                    .username(u.getUsername())
                    .email(u.getEmail())
                    .roleName(roleNames)
                    .active(u.isActive())
                    .totalPermissions(total)
                    .effectiveGrantedCount(effectiveGranted)
                    .explicitGrantCount(explicitGrants)
                    .explicitRevokeCount(explicitRevokes)
                    .grantStatus(status)
                    .build());
        }
        return rows;
    }

    private Set<String> getEffectivePermissionsForUserFromCache(User user, List<DataCenterUserPermission> userOverrides) {
        Set<String> effective = new LinkedHashSet<>();
        if (user.getRoles() != null) {
            for (Role r : user.getRoles()) {
                if (r != null && r.isActive() && !r.isDeleted()) {
                    effective.add("ROLE_" + r.getName().trim().toUpperCase(Locale.ROOT));
                    if (r.getPermissions() != null) {
                        for (Permission p : r.getPermissions()) {
                            if (p != null && p.isActive() && !p.isDeleted() && p.getName() != null) {
                                effective.add(p.getName().trim().toUpperCase(Locale.ROOT));
                            }
                        }
                    }
                }
            }
        }
        for (DataCenterUserPermission ov : userOverrides) {
            if (ov.getPermissionName() == null || ov.getPermissionName().isBlank()) continue;
            String perm = ov.getPermissionName().trim().toUpperCase(Locale.ROOT);
            if ("REVOKE".equalsIgnoreCase(ov.getGrantType())) {
                effective.remove(perm);
            } else if ("GRANT".equalsIgnoreCase(ov.getGrantType())) {
                effective.add(perm);
            }
        }
        return effective;
    }

    @Transactional
    @CacheEvict(value = "userPermissions", allEntries = true)
    public List<DataCenterUserPermissionOverrideRequest.PermissionOverrideItem> updateUserPermissionOverrides(
            DataCenterUserPermissionOverrideRequest request) throws BadRequestException {
        if (request == null || request.getUserId() == null) {
            throw new BadRequestException("User ID is required.");
        }
        User targetUser = userRepository.findById(request.getUserId())
                .filter(u -> !u.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("User not found with id: " + request.getUserId()));

        applyOverridesForSingleUser(targetUser, request.getOverrides());
        log.info("Updated Data Center per-user permission overrides for user {}", targetUser.getUsername());
        return getUserPermissionOverrides(targetUser.getId());
    }

    @Transactional
    @CacheEvict(value = "userPermissions", allEntries = true)
    public List<DataCenterUserAccessSummaryRow> updateBulkUserPermissionOverrides(
            DataCenterBulkUserPermissionOverrideRequest request) throws BadRequestException {
        if (request == null || request.getUserIds() == null || request.getUserIds().isEmpty()) {
            throw new BadRequestException("At least one userId is required.");
        }
        List<DataCenterUserPermissionOverrideRequest.PermissionOverrideItem> resolvedOverrides = resolveBulkOverrides(request);
        List<User> targetUsers = userRepository.findAllById(request.getUserIds()).stream()
                .filter(u -> !u.isDeleted())
                .toList();
        if (targetUsers.isEmpty()) {
            throw new ResourcesNotFoundException("No valid users found for bulk Data Center permission update.");
        }
        for (User targetUser : targetUsers) {
            applyOverridesForSingleUser(targetUser, resolvedOverrides);
        }
        log.info("Updated Data Center permission overrides for {} user(s) (bulkAction={})",
                targetUsers.size(), request.getBulkAction());
        return getAllUsersPermissionSummary();
    }

    private List<DataCenterUserPermissionOverrideRequest.PermissionOverrideItem> resolveBulkOverrides(
            DataCenterBulkUserPermissionOverrideRequest request) throws BadRequestException {
        if (request.getBulkAction() != null && !request.getBulkAction().isBlank()) {
            String grantType = switch (request.getBulkAction().trim().toUpperCase(Locale.ROOT)) {
                case "GRANT_ALL" -> "GRANT";
                case "REVOKE_ALL" -> "REVOKE";
                case "INHERIT_ALL" -> "INHERIT";
                default -> throw new BadRequestException("Unsupported bulkAction: " + request.getBulkAction());
            };
            return ALL_DATA_CENTER_PERMISSION_NAMES.stream()
                    .map(permName -> DataCenterUserPermissionOverrideRequest.PermissionOverrideItem.builder()
                            .permissionName(permName)
                            .grantType(grantType)
                            .build())
                    .toList();
        }
        return request.getOverrides() != null ? request.getOverrides() : Collections.emptyList();
    }

    private void applyOverridesForSingleUser(
            User targetUser,
            List<DataCenterUserPermissionOverrideRequest.PermissionOverrideItem> overrides) throws BadRequestException {
        if (overrides == null || overrides.isEmpty()) {
            return;
        }
        Map<String, DataCenterUserPermission> existingByPerm = userPermissionRepository
                .findByUserIdAndIsDeletedFalse(targetUser.getId())
                .stream()
                .filter(ov -> ov.getPermissionName() != null)
                .collect(Collectors.toMap(
                        ov -> ov.getPermissionName().trim().toUpperCase(Locale.ROOT),
                        Function.identity(),
                        (a, b) -> a));

        List<DataCenterUserPermission> toSave = new ArrayList<>();
        for (DataCenterUserPermissionOverrideRequest.PermissionOverrideItem item : overrides) {
            if (item == null || item.getPermissionName() == null || item.getPermissionName().isBlank()) {
                continue;
            }
            String permName = item.getPermissionName().trim().toUpperCase(Locale.ROOT);
            if (!permName.startsWith("DATA_CENTER_") && !permName.startsWith("DC_FIELD_")) {
                throw new BadRequestException("Invalid Data Center permission name: " + permName);
            }
            String grantType = item.getGrantType() != null ? item.getGrantType().trim().toUpperCase(Locale.ROOT) : "INHERIT";
            DataCenterUserPermission existing = existingByPerm.get(permName);

            if ("INHERIT".equals(grantType)) {
                if (existing != null) {
                    existing.setDeleted(true);
                    toSave.add(existing);
                }
            } else if ("GRANT".equals(grantType) || "REVOKE".equals(grantType)) {
                if (existing == null) {
                    existing = DataCenterUserPermission.builder()
                            .user(targetUser)
                            .permissionName(permName)
                            .grantType(grantType)
                            .build();
                } else {
                    existing.setGrantType(grantType);
                }
                toSave.add(existing);
            } else {
                throw new BadRequestException("Unsupported grantType: " + grantType + ". Use GRANT, REVOKE, or INHERIT.");
            }
        }
        if (!toSave.isEmpty()) {
            userPermissionRepository.saveAll(toSave);
        }
    }

    public DataCenterStageFieldConfigDTO toConfigDto(DataCenterStageFieldConfig cfg) {
        return DataCenterStageFieldConfigDTO.builder()
                .id(cfg.getId())
                .stage(cfg.getStage())
                .fieldKey(cfg.getFieldKey())
                .fieldLabel(cfg.getFieldLabel())
                .fieldGroup(cfg.getFieldGroup())
                .mandatoryForCompletion(cfg.isMandatoryForCompletion())
                .visibleByDefault(cfg.isVisibleByDefault())
                .editableByDefault(cfg.isEditableByDefault())
                .displayOrder(cfg.getDisplayOrder())
                .build();
    }
}
