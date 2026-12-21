package com.swizima.stafftrackapi.service.impl;

import com.swizima.stafftrackapi.dto.PageResponse;
import com.swizima.stafftrackapi.dto.StaffMemberRequest;
import com.swizima.stafftrackapi.dto.StaffMemberResponse;
import com.swizima.stafftrackapi.entity.ClientUserAssignment;
import com.swizima.stafftrackapi.entity.Department;
import com.swizima.stafftrackapi.entity.StaffMember;
import com.swizima.stafftrackapi.entity.UserAccount;
import com.swizima.stafftrackapi.entity.enums.RecordStatus;
import com.swizima.stafftrackapi.entity.enums.StaffStatus;
import com.swizima.stafftrackapi.exception.DuplicateResourceException;
import com.swizima.stafftrackapi.exception.ResourceNotFoundException;
import com.swizima.stafftrackapi.repository.ClientUserAssignmentRepository;
import com.swizima.stafftrackapi.repository.DepartmentRepository;
import com.swizima.stafftrackapi.repository.StaffMemberRepository;
import com.swizima.stafftrackapi.repository.UserAccountRepository;
import com.swizima.stafftrackapi.service.StaffMemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StaffMemberServiceImpl implements StaffMemberService {

    private static final String DEFAULT_STAFF_ROLE = "STAFF_OFFICER";
    private static final String DEFAULT_OTP_CHANNEL = "EMAIL";

    private final StaffMemberRepository staffMemberRepository;
    private final UserAccountRepository userAccountRepository;
    private final ClientUserAssignmentRepository clientUserRepository;
    private final DepartmentRepository departmentRepository;

    @Override
    @Transactional
    public StaffMemberResponse registerStaff(StaffMemberRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        if (staffMemberRepository.existsByEmailIgnoreCaseAndRecordStatusNot(normalizedEmail, RecordStatus.DELETED)) {
            throw new DuplicateResourceException("Staff member with email '" + normalizedEmail + "' is already registered");
        }

        StaffMember staff = new StaffMember();
        staff.setStaffCode(generateStaffCode());
        staff.setRecordStatus(RecordStatus.ACTIVE);
        applyRequest(staff, request, normalizedEmail);

        StaffMember savedStaff = staffMemberRepository.save(staff);
        ensureStaffOfficerAccount(savedStaff);

        return StaffMemberResponse.from(savedStaff);
    }

    @Override
    @Transactional
    public StaffMemberResponse updateStaff(UUID id, StaffMemberRequest request) {
        StaffMember staff = findStaff(id);
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);

        staffMemberRepository.findByEmailIgnoreCaseAndRecordStatusNot(normalizedEmail, RecordStatus.DELETED)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new DuplicateResourceException("Staff member with email '" + normalizedEmail + "' is already registered");
                });

        applyRequest(staff, request, normalizedEmail);
        return StaffMemberResponse.from(staffMemberRepository.save(staff));
    }

    @Override
    public StaffMemberResponse getStaff(UUID id) {
        return StaffMemberResponse.from(findStaff(id));
    }

    @Override
    public List<StaffMemberResponse> getAllStaff() {
        return staffMemberRepository.findAllByRecordStatusNotOrderBySurnameAscLastNameAsc(RecordStatus.DELETED)
                .stream()
                .map(StaffMemberResponse::from)
                .toList();
    }

    @Override
    public PageResponse<StaffMemberResponse> searchStaff(String query,
                                                         String department,
                                                         String dutyStation,
                                                         StaffStatus status,
                                                         Pageable pageable) {
        return PageResponse.from(
                staffMemberRepository.search(query, department, dutyStation, status, RecordStatus.DELETED, pageable)
                        .map(StaffMemberResponse::from)
        );
    }

    @Override
    @Transactional
    public void deleteStaff(UUID id) {
        StaffMember staff = findStaff(id);
        staff.setRecordStatus(RecordStatus.DELETED);
        staffMemberRepository.save(staff);
    }

    private void applyRequest(StaffMember staff, StaffMemberRequest r, String normalizedEmail) {
        if (r.clientRef() != null) {
            staff.setClientRef(r.clientRef());
        }
        staff.setSurname(r.surname().trim());
        staff.setLastName(r.lastName().trim());
        staff.setDesignation(r.designation().trim());
        staff.setDesignationId(r.designationId());
        staff.setEmail(normalizedEmail);
        staff.setAlternativeEmail(normalizeOptional(r.alternativeEmail()));
        staff.setPhone(r.phone().trim());
        staff.setAlternativePhone(normalizeOptional(r.alternativePhone()));
        staff.setDepartment(r.department().trim());
        staff.setDepartmentId(r.departmentId());
        staff.setDutyStation(r.dutyStation().trim());
        staff.setDutyStationId(r.dutyStationId());
        staff.setStatus(r.status() != null ? r.status() : StaffStatus.ACTIVE);
    }

    private void ensureStaffOfficerAccount(StaffMember staff) {
        Optional<UserAccount> existingOpt = userAccountRepository
                .findByEmailIgnoreCaseAndRecordStatusNot(staff.getEmail(), RecordStatus.DELETED);

        UserAccount account;
        if (existingOpt.isPresent()) {
            account = existingOpt.get();
            if (account.getStaffId() == null) {
                account.setStaffId(staff.getId());
                account = userAccountRepository.save(account);
            }
        } else {
            String fullName = (staff.getSurname() + " " + staff.getLastName()).trim();
            account = UserAccount.builder()
                    .staffId(staff.getId())
                    .fullName(fullName)
                    .username(staff.getEmail())
                    .email(staff.getEmail())
                    .phone(staff.getPhone())
                    .designation(staff.getDesignation())
                    .department(staff.getDepartment())
                    .dutyStation(staff.getDutyStation())
                    .role(DEFAULT_STAFF_ROLE)
                    .preferredOtpChannel(DEFAULT_OTP_CHANNEL)
                    .status(staff.getStatus() != null ? staff.getStatus().name() : StaffStatus.ACTIVE.name())
                    .recordStatus(RecordStatus.ACTIVE)
                    .build();
            account = userAccountRepository.save(account);
        }

        ensureClientUserAssignment(account, staff.getDepartmentId());
    }

    private void ensureClientUserAssignment(UserAccount saved, UUID fallbackDepartmentId) {
        List<ClientUserAssignment> existing = clientUserRepository
                .findAllByRecordStatusNotOrderByCreatedAtDesc(RecordStatus.DELETED)
                .stream()
                .filter(cu -> saved.getEmail().equalsIgnoreCase(cu.getUserEmail()))
                .toList();

        boolean alreadyLinked = existing.stream()
                .anyMatch(cu -> saved.getDepartment().equalsIgnoreCase(cu.getClientName()));
        if (alreadyLinked) {
            return;
        }

        Optional<Department> deptOpt = departmentRepository.findByNameIgnoreCaseAndRecordStatusNot(
                saved.getDepartment(), RecordStatus.DELETED);
        String clientCode = deptOpt.map(Department::getCode).orElse("OPM-DEPT");
        UUID clientRef = deptOpt.map(Department::getId).orElse(fallbackDepartmentId);

        String category = switch (saved.getRole()) {
            case "SUPER_ADMIN" -> "SUPER_ADMIN";
            case "OVERALL_HEAD", "DEPARTMENT_HEAD", "DESK_OFFICER" -> "CLIENT_ADMIN";
            default -> "USER";
        };

        ClientUserAssignment link = ClientUserAssignment.builder()
                .clientRef(clientRef)
                .systemUserId(saved.getId())
                .userPhoneNumber(saved.getPhone())
                .userEmail(saved.getEmail())
                .accountCategory(category)
                .clientName(saved.getDepartment())
                .clientCode(clientCode)
                .defaultClient(existing.isEmpty())
                .activationStatus(saved.getStatus())
                .recordStatus(RecordStatus.ACTIVE)
                .build();
        clientUserRepository.save(link);
    }

    private String normalizeOptional(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private StaffMember findStaff(UUID id) {
        return staffMemberRepository.findByIdAndRecordStatusNot(id, RecordStatus.DELETED)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member with id '" + id + "' not found"));
    }

    private String generateStaffCode() {
        long nextNum = staffMemberRepository.count() + 101;
        return "STF-" + nextNum;
    }
}

