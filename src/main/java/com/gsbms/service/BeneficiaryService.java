package com.gsbms.service;

import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.AuditAction;
import com.gsbms.domain.enums.BeneficiaryCategory;
import com.gsbms.domain.enums.BeneficiaryStatus;
import com.gsbms.domain.enums.Gender;
import com.gsbms.domain.enums.NotificationType;
import com.gsbms.domain.enums.RoleCode;
import com.gsbms.dto.beneficiary.BeneficiaryDetailResponse;
import com.gsbms.dto.beneficiary.BeneficiarySummaryResponse;
import com.gsbms.dto.beneficiary.CreateBeneficiaryRequest;
import com.gsbms.dto.beneficiary.LinkBeneficiaryAccountRequest;
import com.gsbms.dto.beneficiary.UpdateBeneficiaryRequest;
import com.gsbms.dto.beneficiary.UpdateOwnProfileRequest;
import com.gsbms.dto.common.PageResponse;
import com.gsbms.entity.Beneficiary;
import com.gsbms.entity.Role;
import com.gsbms.entity.UserAccount;
import com.gsbms.exception.ApiException;
import com.gsbms.repository.ApplicationRepository;
import com.gsbms.repository.BeneficiaryRepository;
import com.gsbms.repository.RoleRepository;
import com.gsbms.repository.UserAccountRepository;
import com.gsbms.security.AppUserDetails;
import com.gsbms.security.CurrentUser;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Beneficiary directory and self-service profile management.
 *
 * <p>Read access is deliberately layered: the directory is limited to DEO,
 * administrator and report officer roles, while scoped staff (verifier, scheme
 * officer, disbursement officer) may only open a citizen record once they have
 * a matching application assignment. A beneficiary may only read their own
 * record. All mutating operations write audit rows and notify the linked login
 * when one exists.</p>
 */
@Service
public class BeneficiaryService {

    private static final int MAX_PAGE_SIZE = 100;

    /** Applications that make a beneficiary visible to disbursement staff. */
    private static final Set<ApplicationStatus> APPROVED_STATUSES = EnumSet.of(
            ApplicationStatus.APPROVED,
            ApplicationStatus.PENDING_DISBURSEMENT,
            ApplicationStatus.PARTIALLY_DISBURSED,
            ApplicationStatus.DISBURSED,
            ApplicationStatus.CLOSED);

    private final BeneficiaryRepository beneficiaryRepository;
    private final ApplicationRepository applicationRepository;
    private final UserAccountRepository userAccountRepository;
    private final RoleRepository roleRepository;
    private final BeneficiaryCodeAllocator beneficiaryCodeAllocator;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final BusinessDate businessDate;

    public BeneficiaryService(BeneficiaryRepository beneficiaryRepository,
                              ApplicationRepository applicationRepository,
                              UserAccountRepository userAccountRepository,
                              RoleRepository roleRepository,
                              BeneficiaryCodeAllocator beneficiaryCodeAllocator,
                              AuditService auditService,
                              NotificationService notificationService,
                              BusinessDate businessDate) {
        this.beneficiaryRepository = beneficiaryRepository;
        this.applicationRepository = applicationRepository;
        this.userAccountRepository = userAccountRepository;
        this.roleRepository = roleRepository;
        this.beneficiaryCodeAllocator = beneficiaryCodeAllocator;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.businessDate = businessDate;
    }

    @Transactional(readOnly = true)
    public PageResponse<BeneficiarySummaryResponse> list(String search, String district,
                                                         BeneficiaryStatus status,
                                                         int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize);
        String normalizedSearch = search == null ? "" : search.trim();
        String normalizedDistrict = district == null ? "" : district.trim();
        Page<Beneficiary> result = beneficiaryRepository.search(
                normalizedSearch, normalizedDistrict, status, pageable);
        return PageResponse.from(result, this::toSummary);
    }

    @Transactional(readOnly = true)
    public List<String> districts() {
        return beneficiaryRepository.findDistinctDistricts();
    }

    @Transactional(readOnly = true)
    public BeneficiaryDetailResponse get(Long id) {
        Beneficiary beneficiary = beneficiaryRepository.findDetailById(id)
                .orElseThrow(() -> ApiException.notFound("No beneficiary with id " + id + "."));
        ensureCanRead(beneficiary, CurrentUser.require());
        return toDetail(beneficiary);
    }

    @Transactional(readOnly = true)
    public BeneficiaryDetailResponse getOwn() {
        AppUserDetails current = CurrentUser.require();
        Beneficiary beneficiary = beneficiaryRepository.findOwnWithAccount(current.getId())
                .orElseThrow(() -> ApiException.notFound(
                        "No beneficiary record is linked to this account."));
        return toDetail(beneficiary);
    }

    @Transactional
    public BeneficiaryDetailResponse create(CreateBeneficiaryRequest request) {
        String phone = request.phone().trim();
        if (beneficiaryRepository.existsByPhoneAndDateOfBirth(phone, request.dateOfBirth())) {
            throw ApiException.conflict("DUPLICATE_BENEFICIARY",
                    "A beneficiary with this phone number and date of birth already exists.");
        }
        validateAge(request.dateOfBirth());

        AppUserDetails current = CurrentUser.require();
        Beneficiary beneficiary = new Beneficiary(beneficiaryCodeAllocator.nextCode(),
                request.fullName().trim(), request.dateOfBirth());
        applyProfile(beneficiary, request.fullName(), request.gender(), phone, request.email(),
                request.addressLine(), request.district(), request.state(), request.pincode(),
                request.annualIncome(), request.category(), request.occupation());
        beneficiary.setStatus(BeneficiaryStatus.ACTIVE);
        beneficiary.setRegisteredAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        userAccountRepository.findById(current.getId()).ifPresent(beneficiary::setCreatedBy);
        beneficiary = beneficiaryRepository.save(beneficiary);

        auditService.recordCurrent(AuditAction.BENEFICIARY_CREATED, "Beneficiary",
                beneficiary.getId(), null, snapshot(beneficiary));
        return toDetail(beneficiary);
    }

    @Transactional
    public BeneficiaryDetailResponse update(Long id, UpdateBeneficiaryRequest request) {
        Beneficiary beneficiary = findBeneficiary(id);
        validateAge(request.dateOfBirth());
        String phone = request.phone().trim();
        if (!phone.equals(beneficiary.getPhone())
                && beneficiaryRepository.existsByPhoneAndDateOfBirth(phone, request.dateOfBirth())) {
            throw ApiException.conflict("DUPLICATE_BENEFICIARY",
                    "Another beneficiary already uses this phone number and date of birth.");
        }

        String before = snapshot(beneficiary);
        applyProfile(beneficiary, request.fullName(), request.gender(), phone, request.email(),
                request.addressLine(), request.district(), request.state(), request.pincode(),
                request.annualIncome(), request.category(), request.occupation());
        beneficiaryRepository.save(beneficiary);

        auditService.recordCurrent(AuditAction.BENEFICIARY_UPDATED, "Beneficiary", id,
                before, snapshot(beneficiary));
        notifyLinked(beneficiary, NotificationType.SYSTEM, "Beneficiary record updated",
                "Your beneficiary record " + beneficiary.getBeneficiaryCode()
                        + " was updated by a staff member.");
        return toDetail(beneficiary);
    }

    @Transactional
    public BeneficiaryDetailResponse changeStatus(Long id, BeneficiaryStatus newStatus) {
        Beneficiary beneficiary = findBeneficiary(id);
        BeneficiaryStatus previous = beneficiary.getStatus();
        if (previous == newStatus) {
            return toDetail(beneficiary);
        }
        beneficiary.setStatus(newStatus);
        beneficiaryRepository.save(beneficiary);

        auditService.recordCurrent(AuditAction.BENEFICIARY_STATUS_CHANGED, "Beneficiary", id,
                previous.name(), newStatus.name());
        notifyLinked(beneficiary, NotificationType.ACCOUNT_STATUS_CHANGED,
                "Beneficiary record status changed",
                "Your beneficiary record " + beneficiary.getBeneficiaryCode()
                        + " is now " + newStatus.name().toLowerCase(Locale.ROOT) + ".");
        return toDetail(beneficiary);
    }

    @Transactional
    public BeneficiaryDetailResponse updateOwn(UpdateOwnProfileRequest request) {
        AppUserDetails current = CurrentUser.require();
        Beneficiary beneficiary = beneficiaryRepository.findOwnWithAccount(current.getId())
                .orElseThrow(() -> ApiException.notFound(
                        "No beneficiary record is linked to this account."));

        String before = snapshot(beneficiary);
        beneficiary.setPhone(request.phone().trim());
        beneficiary.setEmail(blankToNull(request.email()));
        beneficiary.setAddressLine(request.addressLine().trim());
        beneficiary.setDistrict(request.district().trim());
        beneficiary.setState(request.state().trim());
        beneficiary.setPincode(request.pincode());
        beneficiary.setOccupation(blankToNull(request.occupation()));
        beneficiaryRepository.save(beneficiary);

        auditService.recordCurrent(AuditAction.BENEFICIARY_UPDATED, "Beneficiary",
                beneficiary.getId(), before, snapshot(beneficiary));
        return toDetail(beneficiary);
    }

    /**
     * Administrator-assisted linking: attaches an existing login to a citizen
     * record and grants the beneficiary role when it is missing.
     */
    @Transactional
    public BeneficiaryDetailResponse linkAccount(Long id, LinkBeneficiaryAccountRequest request) {
        Beneficiary beneficiary = findBeneficiary(id);
        String username = request.username().trim();
        UserAccount account = userAccountRepository.findWithRolesByUsername(username)
                .orElseThrow(() -> ApiException.notFound("No user account named " + username + "."));

        if (beneficiary.getUserAccount() != null) {
            if (beneficiary.getUserAccount().getId().equals(account.getId())) {
                return toDetail(beneficiary);
            }
            throw ApiException.conflict("BENEFICIARY_ALREADY_LINKED",
                    "This beneficiary record is already linked to another account.");
        }
        if (beneficiaryRepository.existsByUserAccountId(account.getId())) {
            throw ApiException.conflict("ACCOUNT_ALREADY_LINKED",
                    "That account is already linked to another beneficiary record.");
        }

        if (!account.hasRole(RoleCode.BENEFICIARY)) {
            Role role = roleRepository.findByCode(RoleCode.BENEFICIARY)
                    .orElseThrow(() -> new IllegalStateException("BENEFICIARY role is not seeded."));
            account.addRole(role);
            userAccountRepository.save(account);
            auditService.recordCurrent(AuditAction.ROLE_ASSIGNED, "UserAccount", account.getId(),
                    null, RoleCode.BENEFICIARY.name());
        }

        beneficiary.setUserAccount(account);
        beneficiaryRepository.save(beneficiary);
        auditService.recordCurrent(AuditAction.BENEFICIARY_UPDATED, "Beneficiary", id,
                "userAccount=null", "userAccount=" + account.getUsername());
        notifyLinked(beneficiary, NotificationType.SYSTEM, "Beneficiary account linked",
                "Your login is now linked to beneficiary record "
                        + beneficiary.getBeneficiaryCode() + ".");
        return toDetail(beneficiary);
    }

    private Beneficiary findBeneficiary(Long id) {
        return beneficiaryRepository.findDetailById(id)
                .orElseThrow(() -> ApiException.notFound("No beneficiary with id " + id + "."));
    }

    /**
     * Role- and ownership-based read gate. Administrators, DEOs and report
     * officers see every record; other staff need an application assignment
     * that establishes a legitimate operational need.
     */
    private void ensureCanRead(Beneficiary beneficiary, AppUserDetails current) {
        if (current.hasRole(RoleCode.ADMINISTRATOR)
                || current.hasRole(RoleCode.DATA_ENTRY_OPERATOR)
                || current.hasRole(RoleCode.REPORT_OFFICER)) {
            return;
        }
        if (current.hasRole(RoleCode.BENEFICIARY)) {
            UserAccount linked = beneficiary.getUserAccount();
            if (linked != null && linked.getId().equals(current.getId())) {
                return;
            }
            throw new ApiException(HttpStatus.FORBIDDEN, "BENEFICIARY_RECORD_FORBIDDEN",
                    "You can only view your own beneficiary record.");
        }
        if (current.hasRole(RoleCode.VERIFIER)
                && applicationRepository.existsByBeneficiaryIdAndAssignedVerifierId(
                        beneficiary.getId(), current.getId())) {
            return;
        }
        if (current.hasRole(RoleCode.SCHEME_OFFICER)
                && applicationRepository.existsByBeneficiaryIdAndAssignedOfficerId(
                        beneficiary.getId(), current.getId())) {
            return;
        }
        if (current.hasRole(RoleCode.DISBURSEMENT_OFFICER)
                && applicationRepository.existsByBeneficiaryIdAndStatusIn(
                        beneficiary.getId(), APPROVED_STATUSES)) {
            return;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "BENEFICIARY_RECORD_FORBIDDEN",
                "You do not have a work assignment that permits viewing this record.");
    }

    private void applyProfile(Beneficiary beneficiary, String fullName, Gender gender,
                              String phone, String email, String addressLine, String district,
                              String state, String pincode, BigDecimal annualIncome,
                              BeneficiaryCategory category, String occupation) {
        beneficiary.setFullName(fullName.trim());
        beneficiary.setGender(gender);
        beneficiary.setPhone(phone);
        beneficiary.setEmail(blankToNull(email));
        beneficiary.setAddressLine(addressLine.trim());
        beneficiary.setDistrict(district.trim());
        beneficiary.setState(state.trim());
        beneficiary.setPincode(pincode);
        beneficiary.setAnnualIncome(annualIncome);
        beneficiary.setCategory(category);
        beneficiary.setOccupation(blankToNull(occupation));
    }

    private void validateAge(LocalDate dateOfBirth) {
        int age = Period.between(dateOfBirth, businessDate.today()).getYears();
        if (age < 0 || age > 120) {
            throw ApiException.badRequest("INVALID_DATE_OF_BIRTH",
                    "Date of birth must correspond to an age between 0 and 120 years.");
        }
    }

    private void notifyLinked(Beneficiary beneficiary, NotificationType type, String title,
                              String message) {
        notificationService.notify(beneficiary.getUserAccount(), type, title, message,
                "Beneficiary", beneficiary.getId());
    }

    private BeneficiarySummaryResponse toSummary(Beneficiary beneficiary) {
        UserAccount account = beneficiary.getUserAccount();
        return new BeneficiarySummaryResponse(
                beneficiary.getId(),
                beneficiary.getBeneficiaryCode(),
                beneficiary.getFullName(),
                beneficiary.getDateOfBirth(),
                beneficiary.getAge(businessDate.today()),
                beneficiary.getGender(),
                beneficiary.getPhone(),
                beneficiary.getDistrict(),
                beneficiary.getState(),
                beneficiary.getCategory(),
                beneficiary.getAnnualIncome(),
                beneficiary.getStatus(),
                account == null ? null : account.getId(),
                account == null ? null : account.getUsername(),
                beneficiary.getRegisteredAt());
    }

    private BeneficiaryDetailResponse toDetail(Beneficiary beneficiary) {
        UserAccount account = beneficiary.getUserAccount();
        UserAccount creator = beneficiary.getCreatedBy();
        return new BeneficiaryDetailResponse(
                beneficiary.getId(),
                beneficiary.getBeneficiaryCode(),
                beneficiary.getFullName(),
                beneficiary.getDateOfBirth(),
                beneficiary.getAge(businessDate.today()),
                beneficiary.getGender(),
                beneficiary.getPhone(),
                beneficiary.getEmail(),
                beneficiary.getAddressLine(),
                beneficiary.getDistrict(),
                beneficiary.getState(),
                beneficiary.getPincode(),
                beneficiary.getAnnualIncome(),
                beneficiary.getCategory(),
                beneficiary.getOccupation(),
                beneficiary.getStatus(),
                beneficiary.getRegisteredAt(),
                account == null ? null : account.getId(),
                account == null ? null : account.getUsername(),
                account == null ? null : account.getStatus(),
                account == null ? null : account.getLastLoginAt(),
                creator == null ? null : creator.getFullName(),
                beneficiary.getCreatedAt(),
                beneficiary.getUpdatedAt());
    }

    private static String snapshot(Beneficiary beneficiary) {
        return "fullName=" + beneficiary.getFullName()
                + "; phone=" + beneficiary.getPhone()
                + "; district=" + beneficiary.getDistrict()
                + "; category=" + beneficiary.getCategory()
                + "; annualIncome=" + beneficiary.getAnnualIncome()
                + "; status=" + beneficiary.getStatus();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}