package com.app.datadistribution.service.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.app.datadistribution.dto.datacenter.DataCenterRecordRequest;
import com.app.datadistribution.dto.datacenter.DataCenterRecordResponse;
import com.app.datadistribution.entity.DataCenterRecord;
import com.app.datadistribution.entity.DataCenterStageFieldConfig;
import com.app.datadistribution.enums.DataCenterStage;
import com.app.datadistribution.enums.PermissionType;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.UnauthorizedException;
import com.app.datadistribution.repository.DataCenterStageFieldConfigRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class DataCenterFieldSecurityService {

    private final DataCenterStageFieldConfigRepository stageFieldConfigRepository;

    private static final Map<String, PermissionType> FIELD_READ_PERMS = buildReadPermMap();
    private static final Map<String, PermissionType> FIELD_WRITE_PERMS = buildWritePermMap();
    private static final Set<String> DEFAULT_VALIDATION_MANDATORY_FIELDS = Set.of(
            "fullName", "studentPhone", "city", "state", "stream", "board");
    private static final Set<String> DEFAULT_COLLECTION_MANDATORY_FIELDS = Set.of("studentPhone");

    private static Map<String, PermissionType> buildReadPermMap() {
        Map<String, PermissionType> m = new LinkedHashMap<>();
        m.put("fullName", PermissionType.DC_FIELD_FULL_NAME_READ);
        m.put("studentPhone", PermissionType.DC_FIELD_STUDENT_PHONE_READ);
        m.put("parentGuardianPhone", PermissionType.DC_FIELD_PARENT_PHONE_READ);
        m.put("alternatePhoneNumber", PermissionType.DC_FIELD_ALTERNATE_PHONE_READ);
        m.put("email", PermissionType.DC_FIELD_EMAIL_READ);
        m.put("city", PermissionType.DC_FIELD_CITY_READ);
        m.put("state", PermissionType.DC_FIELD_STATE_READ);
        m.put("country", PermissionType.DC_FIELD_COUNTRY_READ);
        m.put("address", PermissionType.DC_FIELD_ADDRESS_READ);
        m.put("preferredLocation", PermissionType.DC_FIELD_PREFERRED_LOCATION_READ);
        m.put("personalDetails", PermissionType.DC_FIELD_PERSONAL_DETAILS_READ);
        m.put("grade", PermissionType.DC_FIELD_GRADE_READ);
        m.put("board", PermissionType.DC_FIELD_BOARD_READ);
        m.put("stream", PermissionType.DC_FIELD_STREAM_READ);
        m.put("school", PermissionType.DC_FIELD_SCHOOL_READ);
        m.put("courseType", PermissionType.DC_FIELD_COURSE_TYPE_READ);
        m.put("course", PermissionType.DC_FIELD_COURSE_READ);
        m.put("interestedCourses", PermissionType.DC_FIELD_INTERESTED_COURSES_READ);
        m.put("program", PermissionType.DC_FIELD_PROGRAM_READ);
        m.put("specialization", PermissionType.DC_FIELD_SPECIALIZATION_READ);
        m.put("academicDetails", PermissionType.DC_FIELD_ACADEMIC_DETAILS_READ);
        m.put("collectionSource", PermissionType.DC_FIELD_COLLECTION_SOURCE_READ);
        m.put("validationRemarks", PermissionType.DC_FIELD_VALIDATION_REMARKS_READ);
        m.put("communityRemarks", PermissionType.DC_FIELD_COMMUNITY_REMARKS_READ);
        m.put("followUp", PermissionType.DC_FIELD_FOLLOW_UP_READ);
        m.put("auditInfo", PermissionType.DC_FIELD_AUDIT_INFO_READ);
        return Collections.unmodifiableMap(m);
    }

    private static Map<String, PermissionType> buildWritePermMap() {
        Map<String, PermissionType> m = new LinkedHashMap<>();
        m.put("fullName", PermissionType.DC_FIELD_FULL_NAME_WRITE);
        m.put("studentPhone", PermissionType.DC_FIELD_STUDENT_PHONE_WRITE);
        m.put("parentGuardianPhone", PermissionType.DC_FIELD_PARENT_PHONE_WRITE);
        m.put("alternatePhoneNumber", PermissionType.DC_FIELD_ALTERNATE_PHONE_WRITE);
        m.put("email", PermissionType.DC_FIELD_EMAIL_WRITE);
        m.put("city", PermissionType.DC_FIELD_CITY_WRITE);
        m.put("state", PermissionType.DC_FIELD_STATE_WRITE);
        m.put("country", PermissionType.DC_FIELD_COUNTRY_WRITE);
        m.put("address", PermissionType.DC_FIELD_ADDRESS_WRITE);
        m.put("preferredLocation", PermissionType.DC_FIELD_PREFERRED_LOCATION_WRITE);
        m.put("personalDetails", PermissionType.DC_FIELD_PERSONAL_DETAILS_WRITE);
        m.put("grade", PermissionType.DC_FIELD_GRADE_WRITE);
        m.put("board", PermissionType.DC_FIELD_BOARD_WRITE);
        m.put("stream", PermissionType.DC_FIELD_STREAM_WRITE);
        m.put("school", PermissionType.DC_FIELD_SCHOOL_WRITE);
        m.put("courseType", PermissionType.DC_FIELD_COURSE_TYPE_WRITE);
        m.put("course", PermissionType.DC_FIELD_COURSE_WRITE);
        m.put("interestedCourses", PermissionType.DC_FIELD_INTERESTED_COURSES_WRITE);
        m.put("program", PermissionType.DC_FIELD_PROGRAM_WRITE);
        m.put("specialization", PermissionType.DC_FIELD_SPECIALIZATION_WRITE);
        m.put("academicDetails", PermissionType.DC_FIELD_ACADEMIC_DETAILS_WRITE);
        m.put("collectionSource", PermissionType.DC_FIELD_COLLECTION_SOURCE_WRITE);
        m.put("validationRemarks", PermissionType.DC_FIELD_VALIDATION_REMARKS_WRITE);
        m.put("communityRemarks", PermissionType.DC_FIELD_COMMUNITY_REMARKS_WRITE);
        m.put("followUp", PermissionType.DC_FIELD_FOLLOW_UP_WRITE);
        return Collections.unmodifiableMap(m);
    }

    public Map<String, Boolean> computeReadableFieldMap(Set<String> authorities) {
        boolean isAdmin = isSystemAdmin(authorities);
        Map<String, Boolean> map = new LinkedHashMap<>();
        FIELD_READ_PERMS.forEach((key, perm) -> map.put(key, isAdmin || authorities.contains(perm.name())));
        return map;
    }

    public Map<String, Boolean> computeWritableFieldMap(Set<String> authorities) {
        boolean isAdmin = isSystemAdmin(authorities);
        Map<String, Boolean> map = new LinkedHashMap<>();
        FIELD_WRITE_PERMS.forEach((key, perm) -> map.put(key, isAdmin || authorities.contains(perm.name())));
        return map;
    }

    public DataCenterRecordResponse sanitizeResponse(
            DataCenterRecordResponse response,
            DataCenterStage stage,
            Set<String> authorities) {
        if (response == null) return null;
        if (isSystemAdmin(authorities)) {
            return response;
        }
        Map<String, DataCenterStageFieldConfig> stageCfg = loadStageConfigMap(stage);

        if (!canRead("fullName", authorities, stageCfg)) response.setFullName(null);
        if (!canRead("studentPhone", authorities, stageCfg)) {
            response.setStudentPhone(null);
            response.setNormalizedPhone(null);
            response.setOriginalCollectedPhone(null);
            response.setPhoneOwnershipType(null);
        }
        if (!canRead("parentGuardianPhone", authorities, stageCfg)) response.setParentGuardianPhone(null);
        if (!canRead("alternatePhoneNumber", authorities, stageCfg)) response.setAlternatePhoneNumber(null);
        if (!canRead("email", authorities, stageCfg)) response.setEmail(null);
        if (!canRead("city", authorities, stageCfg)) response.setCity(null);
        if (!canRead("state", authorities, stageCfg)) response.setState(null);
        if (!canRead("country", authorities, stageCfg)) response.setCountry(null);
        if (!canRead("address", authorities, stageCfg)) response.setAddress(null);
        if (!canRead("preferredLocation", authorities, stageCfg)) {
            response.setPreferredStudyState(null);
            response.setPreferredStudyCity(null);
        }
        if (!canRead("personalDetails", authorities, stageCfg)) {
            response.setDateOfBirth(null);
            response.setGender(null);
            response.setStudentCategory(null);
        }

        if (!canRead("grade", authorities, stageCfg)) response.setGrade(null);
        if (!canRead("board", authorities, stageCfg)) response.setBoard(null);
        if (!canRead("stream", authorities, stageCfg)) response.setStream(null);
        if (!canRead("school", authorities, stageCfg)) response.setSchool(null);
        if (!canRead("courseType", authorities, stageCfg)) response.setCourseType(null);
        if (!canRead("course", authorities, stageCfg)) response.setCourse(null);
        if (!canRead("interestedCourses", authorities, stageCfg)) response.setInterestedCourses(null);
        if (!canRead("program", authorities, stageCfg)) {
            response.setProgram(null);
            response.setPrograms(null);
        }
        if (!canRead("specialization", authorities, stageCfg)) response.setSpecialization(null);
        if (!canRead("academicDetails", authorities, stageCfg)) {
            response.setAcademicSession(null);
            response.setAcademicYear(null);
            response.setPassingYear(null);
            response.setCurrentAcademicStatus(null);
        }

        if (!canRead("collectionSource", authorities, stageCfg)) {
            response.setSource(null);
            response.setCollectionSource(null);
            response.setOriginalImportSource(null);
            response.setCollectionCampaign(null);
            response.setSourceRemarks(null);
            response.setImportBatchCode(null);
        }
        if (!canRead("validationRemarks", authorities, stageCfg)) {
            response.setValidationRemarks(null);
            response.setRejectionReason(null);
        }
        if (!canRead("communityRemarks", authorities, stageCfg)) {
            response.setCommunityRemarks(null);
        }
        if (!canRead("followUp", authorities, stageCfg)) {
            response.setLastContactedAt(null);
            response.setNextFollowUpDate(null);
        }
        if (!canRead("auditInfo", authorities, stageCfg)) {
            response.setCollectedByUser(null);
            response.setValidatedByUser(null);
            response.setCommunityOwnerUser(null);
            response.setCurrentAssignedUser(null);
            response.setTransferredByUser(null);
            response.setCreatedBy(null);
            response.setUpdatedBy(null);
        }

        return response;
    }

    public void validateFieldUpdates(
            DataCenterRecord existing,
            DataCenterRecordRequest req,
            DataCenterStage stage,
            Set<String> authorities) throws UnauthorizedException {
        if (req == null || isSystemAdmin(authorities)) {
            return;
        }
        Map<String, DataCenterStageFieldConfig> stageCfg = loadStageConfigMap(stage);

        if (req.getFullName() != null && isDifferent(existing.getFullName(), req.getFullName())) {
            requireWrite("fullName", "Student Name", authorities, stageCfg);
        }
        if (req.getStudentPhone() != null && isDifferent(existing.getStudentPhone(), req.getStudentPhone())) {
            requireWrite("studentPhone", "Student Phone Number", authorities, stageCfg);
        }
        if (req.getPhoneOwnershipType() != null && existing.getPhoneOwnershipType() != req.getPhoneOwnershipType()) {
            requireWrite("studentPhone", "Phone Ownership Type", authorities, stageCfg);
        }
        if (req.getParentGuardianPhone() != null && isDifferent(existing.getParentGuardianPhone(), req.getParentGuardianPhone())) {
            requireWrite("parentGuardianPhone", "Parent/Guardian Phone", authorities, stageCfg);
        }
        if (req.getAlternatePhoneNumber() != null && isDifferent(existing.getAlternatePhoneNumber(), req.getAlternatePhoneNumber())) {
            requireWrite("alternatePhoneNumber", "Alternate Phone", authorities, stageCfg);
        }
        if (req.getEmail() != null && isDifferent(existing.getEmail(), req.getEmail())) {
            requireWrite("email", "Email Address", authorities, stageCfg);
        }
        if (req.getCity() != null && isDifferent(existing.getCity(), req.getCity())) {
            requireWrite("city", "City", authorities, stageCfg);
        }
        if (req.getState() != null && isDifferent(existing.getState(), req.getState())) {
            requireWrite("state", "State", authorities, stageCfg);
        }
        if (req.getCountry() != null && isDifferent(existing.getCountry(), req.getCountry())) {
            requireWrite("country", "Country", authorities, stageCfg);
        }
        if (req.getAddress() != null && isDifferent(existing.getAddress(), req.getAddress())) {
            requireWrite("address", "Address", authorities, stageCfg);
        }
        if ((req.getPreferredStudyState() != null && isDifferent(existing.getPreferredStudyState(), req.getPreferredStudyState()))
                || (req.getPreferredStudyCity() != null && isDifferent(existing.getPreferredStudyCity(), req.getPreferredStudyCity()))) {
            requireWrite("preferredLocation", "Preferred Study Location", authorities, stageCfg);
        }
        if ((req.getDateOfBirth() != null && !Objects.equals(existing.getDateOfBirth(), req.getDateOfBirth()))
                || (req.getGender() != null && isDifferent(existing.getGender(), req.getGender()))
                || (req.getStudentCategory() != null && isDifferent(existing.getStudentCategory(), req.getStudentCategory()))) {
            requireWrite("personalDetails", "Personal Details", authorities, stageCfg);
        }
        if (req.getGradeId() != null && !Objects.equals(existing.getGrade() != null ? existing.getGrade().getId() : null, req.getGradeId())) {
            requireWrite("grade", "Grade", authorities, stageCfg);
        }
        if (req.getBoardId() != null && !Objects.equals(existing.getBoard() != null ? existing.getBoard().getId() : null, req.getBoardId())) {
            requireWrite("board", "Board", authorities, stageCfg);
        }
        if (req.getStreamId() != null && !Objects.equals(existing.getStream() != null ? existing.getStream().getId() : null, req.getStreamId())) {
            requireWrite("stream", "Stream", authorities, stageCfg);
        }
        if (req.getCourseTypeId() != null && !Objects.equals(existing.getCourseType() != null ? existing.getCourseType().getId() : null, req.getCourseTypeId())) {
            requireWrite("courseType", "Course Type", authorities, stageCfg);
        }
        if (req.getCourseId() != null && !Objects.equals(existing.getCourse() != null ? existing.getCourse().getId() : null, req.getCourseId())) {
            requireWrite("course", "Course", authorities, stageCfg);
        }
        if (req.getInterestedCourseIds() != null) {
            Set<UUID> currentIds = existing.getInterestedCourses() != null
                    ? existing.getInterestedCourses().stream().map(c -> c.getId()).collect(Collectors.toSet())
                    : Collections.emptySet();
            if (!currentIds.equals(new HashSet<>(req.getInterestedCourseIds()))) {
                requireWrite("interestedCourses", "Course Interests", authorities, stageCfg);
            }
        }
        if (req.getProgramIds() != null || req.getProgramId() != null) {
            Set<UUID> currentProgIds = existing.getPrograms() != null
                    ? existing.getPrograms().stream().map(p -> p.getId()).collect(Collectors.toSet())
                    : new HashSet<>();
            if (existing.getProgram() != null) currentProgIds.add(existing.getProgram().getId());
            Set<UUID> reqProgIds = new HashSet<>();
            if (req.getProgramIds() != null) reqProgIds.addAll(req.getProgramIds());
            if (req.getProgramId() != null) reqProgIds.add(req.getProgramId());
            if (!currentProgIds.equals(reqProgIds)) {
                requireWrite("program", "Program Interests", authorities, stageCfg);
            }
        }
        if (req.getSpecialization() != null && isDifferent(existing.getSpecialization(), req.getSpecialization())) {
            requireWrite("specialization", "Specialization", authorities, stageCfg);
        }
        if (req.getSchool() != null && isDifferent(existing.getSchool(), req.getSchool())) {
            requireWrite("school", "School", authorities, stageCfg);
        }
        if ((req.getAcademicSession() != null && isDifferent(existing.getAcademicSession(), req.getAcademicSession()))
                || (req.getAcademicYear() != null && isDifferent(existing.getAcademicYear(), req.getAcademicYear()))
                || (req.getPassingYear() != null && !Objects.equals(existing.getPassingYear(), req.getPassingYear()))
                || (req.getCurrentAcademicStatus() != null && isDifferent(existing.getCurrentAcademicStatus(), req.getCurrentAcademicStatus()))) {
            requireWrite("academicDetails", "Academic Details", authorities, stageCfg);
        }
        if ((req.getSourceId() != null && !Objects.equals(existing.getSource() != null ? existing.getSource().getId() : null, req.getSourceId()))
                || (req.getCollectionSource() != null && isDifferent(existing.getCollectionSource(), req.getCollectionSource()))
                || (req.getCollectionCampaign() != null && isDifferent(existing.getCollectionCampaign(), req.getCollectionCampaign()))
                || (req.getSourceRemarks() != null && isDifferent(existing.getSourceRemarks(), req.getSourceRemarks()))) {
            requireWrite("collectionSource", "Source", authorities, stageCfg);
        }
        if ((req.getValidationRemarks() != null && isDifferent(existing.getValidationRemarks(), req.getValidationRemarks()))
                || (req.getRejectionReason() != null && isDifferent(existing.getRejectionReason(), req.getRejectionReason()))) {
            requireWrite("validationRemarks", "Validation Remarks", authorities, stageCfg);
        }
        if (req.getCommunityRemarks() != null && isDifferent(existing.getCommunityRemarks(), req.getCommunityRemarks())) {
            requireWrite("communityRemarks", "Community Remarks", authorities, stageCfg);
        }
        if ((req.getLastContactedAt() != null && !Objects.equals(existing.getLastContactedAt(), req.getLastContactedAt()))
                || (req.getNextFollowUpDate() != null && !Objects.equals(existing.getNextFollowUpDate(), req.getNextFollowUpDate()))) {
            requireWrite("followUp", "Follow-up Date", authorities, stageCfg);
        }
    }

    public void validateMandatoryFieldsForStage(DataCenterRecord record, DataCenterStage targetStage)
            throws BadRequestException {
        Set<String> requiredKeys = resolveMandatoryFieldKeys(targetStage);
        List<String> missing = new ArrayList<>();

        for (String key : requiredKeys) {
            if (!isFieldPopulated(record, key)) {
                missing.add(toFriendlyFieldName(key));
            }
        }
        if (!missing.isEmpty()) {
            throw new BadRequestException("Cannot complete " + targetStage.name()
                    + " stage. Missing mandatory field(s): " + String.join(", ", missing));
        }
    }

    private Set<String> resolveMandatoryFieldKeys(DataCenterStage stage) {
        List<DataCenterStageFieldConfig> configs = stageFieldConfigRepository
                .findByStageAndIsDeletedFalseOrderByDisplayOrderAsc(stage);
        Set<String> keys = new HashSet<>();
        if (configs != null && !configs.isEmpty()) {
            for (DataCenterStageFieldConfig cfg : configs) {
                if (cfg.isMandatoryForCompletion()) {
                    keys.add(cfg.getFieldKey());
                }
            }
        } else if (stage == DataCenterStage.VALIDATION) {
            keys.addAll(DEFAULT_VALIDATION_MANDATORY_FIELDS);
        } else if (stage == DataCenterStage.COLLECTED) {
            keys.addAll(DEFAULT_COLLECTION_MANDATORY_FIELDS);
        }

        // Core structural invariants strictly enforced regardless of configuration overrides
        if (stage == DataCenterStage.COLLECTED) {
            keys.add("studentPhone");
        } else if (stage == DataCenterStage.VALIDATION) {
            keys.addAll(DEFAULT_VALIDATION_MANDATORY_FIELDS);
        }
        return keys;
    }

    private boolean isFieldPopulated(DataCenterRecord r, String key) {
        if (r == null || key == null) return false;
        return switch (key) {
            case "fullName" -> hasText(r.getFullName());
            case "studentPhone" -> hasValidPhone(r.getStudentPhone()) && hasValidPhone(r.getNormalizedPhone());
            case "parentGuardianPhone" -> hasValidPhone(r.getParentGuardianPhone());
            case "alternatePhoneNumber" -> hasValidPhone(r.getAlternatePhoneNumber());
            case "email" -> hasText(r.getEmail()) && r.getEmail().contains("@");
            case "city" -> hasText(r.getCity());
            case "state" -> hasText(r.getState());
            case "country" -> hasText(r.getCountry());
            case "address" -> hasText(r.getAddress());
            case "preferredLocation" -> hasText(r.getPreferredStudyState()) && hasText(r.getPreferredStudyCity());
            case "personalDetails" -> r.getDateOfBirth() != null || hasText(r.getGender()) || hasText(r.getStudentCategory());
            case "grade" -> r.getGrade() != null && !r.getGrade().isDeleted();
            case "board" -> r.getBoard() != null && !r.getBoard().isDeleted();
            case "stream" -> r.getStream() != null && !r.getStream().isDeleted();
            case "courseType" -> r.getCourseType() != null && !r.getCourseType().isDeleted();
            case "course" -> r.getCourse() != null && !r.getCourse().isDeleted();
            case "interestedCourses" -> r.getInterestedCourses() != null && !r.getInterestedCourses().isEmpty();
            case "program" -> (r.getProgram() != null && !r.getProgram().isDeleted())
                    || (r.getPrograms() != null && !r.getPrograms().isEmpty());
            case "specialization" -> hasText(r.getSpecialization());
            case "school" -> hasText(r.getSchool());
            case "academicDetails" -> hasText(r.getAcademicSession()) || hasText(r.getAcademicYear())
                    || r.getPassingYear() != null || hasText(r.getStudentCategory());
            case "collectionSource" -> (r.getSource() != null && !r.getSource().isDeleted()) || hasText(r.getCollectionSource());
            case "validationRemarks" -> hasText(r.getValidationRemarks());
            case "communityRemarks" -> hasText(r.getCommunityRemarks());
            case "followUp" -> r.getNextFollowUpDate() != null || r.getLastContactedAt() != null;
            default -> true;
        };
    }

    private boolean hasValidPhone(String phone) {
        if (!hasText(phone)) return false;
        String digits = phone.replaceAll("[^0-9]", "");
        return digits.length() >= 10;
    }

    private String toFriendlyFieldName(String key) {
        return switch (key) {
            case "fullName" -> "Student Name";
            case "studentPhone" -> "Student Phone Number";
            case "parentGuardianPhone" -> "Parent/Guardian Phone";
            case "alternatePhoneNumber" -> "Alternate Phone";
            case "email" -> "Email";
            case "city" -> "City";
            case "state" -> "State";
            case "country" -> "Country";
            case "address" -> "Address";
            case "board" -> "Board";
            case "stream" -> "Stream";
            case "grade" -> "Grade";
            case "course" -> "Course";
            case "program" -> "Program";
            case "courseType" -> "Course Type";
            case "interestedCourses" -> "Interested Courses";
            case "preferredLocation" -> "Preferred Study Location";
            case "personalDetails" -> "Personal Details";
            case "specialization" -> "Specialization";
            case "school" -> "School";
            case "academicDetails" -> "Academic Details";
            case "collectionSource" -> "Source";
            case "validationRemarks" -> "Validation Remarks";
            case "communityRemarks" -> "Community Remarks";
            case "followUp" -> "Follow-up Date";
            default -> key;
        };
    }

    public boolean canRead(String fieldKey, Set<String> authorities, Map<String, DataCenterStageFieldConfig> stageCfg) {
        if (isSystemAdmin(authorities)) return true;
        DataCenterStageFieldConfig cfg = stageCfg.get(fieldKey);
        if (cfg != null && !cfg.isVisibleByDefault()) {
            return false;
        }
        PermissionType readPerm = FIELD_READ_PERMS.get(fieldKey);
        return readPerm == null || authorities.contains(readPerm.name());
    }

    private void requireWrite(
            String fieldKey,
            String displayName,
            Set<String> authorities,
            Map<String, DataCenterStageFieldConfig> stageCfg) throws UnauthorizedException {
        DataCenterStageFieldConfig cfg = stageCfg.get(fieldKey);
        if (cfg != null && !cfg.isEditableByDefault()) {
            throw new UnauthorizedException("Field '" + displayName + "' is read-only for the current stage configuration.");
        }
        PermissionType writePerm = FIELD_WRITE_PERMS.get(fieldKey);
        if (writePerm != null && !authorities.contains(writePerm.name())) {
            log.warn("Unauthorized Data Center field update attempt on '{}'. Missing {}", fieldKey, writePerm.name());
            throw new UnauthorizedException("You do not have permission to edit field: " + displayName);
        }
    }

    private Map<String, DataCenterStageFieldConfig> loadStageConfigMap(DataCenterStage stage) {
        if (stage == null) return Collections.emptyMap();
        List<DataCenterStageFieldConfig> list = stageFieldConfigRepository
                .findByStageAndIsDeletedFalseOrderByDisplayOrderAsc(stage);
        if (list == null || list.isEmpty()) return Collections.emptyMap();
        Map<String, DataCenterStageFieldConfig> map = new HashMap<>();
        for (DataCenterStageFieldConfig cfg : list) {
            map.put(cfg.getFieldKey(), cfg);
        }
        return map;
    }

    private boolean isSystemAdmin(Set<String> authorities) {
        return authorities != null && (authorities.contains("ROLE_SUPER_ADMIN")
                || authorities.contains("ROLE_ADMIN")
                || authorities.contains("SUPER_ADMIN")
                || authorities.contains("ADMIN"));
    }

    private boolean hasText(String s) {
        return s != null && !s.trim().isEmpty();
    }

    private boolean isDifferent(String val1, String val2) {
        String s1 = val1 != null ? val1.trim() : "";
        String s2 = val2 != null ? val2.trim() : "";
        return !s1.equals(s2);
    }
}
