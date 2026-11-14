package com.gsbms.service;

import com.gsbms.domain.enums.AuditAction;
import com.gsbms.domain.enums.RoleCode;
import com.gsbms.domain.enums.UserStatus;
import com.gsbms.dto.common.PageResponse;
import com.gsbms.dto.user.CreateUserRequest;
import com.gsbms.dto.user.RoleResponse;
import com.gsbms.dto.user.TemporaryPasswordResponse;
import com.gsbms.dto.user.UpdateRolesRequest;
import com.gsbms.dto.user.UpdateUserRequest;
import com.gsbms.dto.user.UserCreationResponse;
import com.gsbms.dto.user.UserDetailResponse;
import com.gsbms.dto.user.UserSummaryResponse;
import com.gsbms.entity.Beneficiary;
import com.gsbms.entity.Role;
import com.gsbms.entity.UserAccount;
import com.gsbms.exception.ApiException;
import com.gsbms.repository.BeneficiaryRepository;
import com.gsbms.repository.RoleRepository;
import com.gsbms.repository.UserAccountRepository;
import com.gsbms.security.AppUserDetails;
import com.gsbms.security.CurrentUser;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrator-only account administration. Guards prevent an administrator
 * from locking themselves out or removing the final active administrator.
 */
@Service
public class UserManagementService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int TEMPORARY_PASSWORD_LENGTH = 16;
    private static final String UPPERCASE = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWERCASE = "abcdefghijkmnopqrstuvwxyz";
    private static final String DIGITS = "23456789";
    private static final String SPECIAL = "!@#$%^&*()-_=+";

    private final UserAccountRepository userAccountRepository;
    private final BeneficiaryRepository beneficiaryRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final AuditService auditService;
    private final SecureRandom secureRandom = new SecureRandom();

    public UserManagementService(UserAccountRepository userAccountRepository,
                                 BeneficiaryRepository beneficiaryRepository,
                                 RoleRepository roleRepository,
                                 PasswordEncoder passwordEncoder,
                                 PasswordPolicy passwordPolicy,
                                 AuditService auditService) {
        this.userAccountRepository = userAccountRepository;
        this.beneficiaryRepository = beneficiaryRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<UserSummaryResponse> list(String search, RoleCode role, UserStatus status,
                                                  int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize);
        String normalizedSearch = search == null ? "" : search.trim();
        Page<UserAccount> result = userAccountRepository.search(
                normalizedSearch, status, role, pageable);
        return PageResponse.from(result, this::toSummary);
    }

    @Transactional(readOnly = true)
    public UserDetailResponse get(Long id) {
        return toDetail(findAccount(id));
    }

    @Transactional
    public UserCreationResponse create(CreateUserRequest request) {
        String username = request.username().trim();
        String email = request.email().trim().toLowerCase(Locale.ROOT);

        if (request.roles().contains(RoleCode.BENEFICIARY)) {
            throw ApiException.conflict("BENEFICIARY_ROLE_RESTRICTED",
                    "Beneficiary accounts are created through public registration, not the staff directory.");
        }
        if (userAccountRepository.existsByUsernameIgnoreCase(username)) {
            throw ApiException.conflict("USERNAME_TAKEN", "That username is already in use.");
        }
        if (userAccountRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "That email address is already registered.");
        }

        String temporaryPassword = null;
        String rawPassword = request.password();
        if (rawPassword == null || rawPassword.isBlank()) {
            temporaryPassword = generateTemporaryPassword();
            rawPassword = temporaryPassword;
        } else {
            passwordPolicy.validate(username, rawPassword, rawPassword, "password", "password");
        }

        UserAccount account = new UserAccount(username, email,
                passwordEncoder.encode(rawPassword), request.fullName().trim());
        account.setPhone(blankToNull(request.phone()));
        account.setRoles(new LinkedHashSet<>(resolveRoles(request.roles())));
        account.setMustChangePassword(true);
        account.setPasswordChangedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        account = userAccountRepository.save(account);

        auditService.record(account, AuditAction.USER_CREATED, "UserAccount", account.getId(),
                null, account.getUsername());
        auditService.record(account, AuditAction.ROLE_ASSIGNED, "UserAccount", account.getId(),
                null, codesOf(account).toString());

        return new UserCreationResponse(toDetail(account), temporaryPassword);
    }

    @Transactional
    public UserDetailResponse update(Long id, UpdateUserRequest request) {
        UserAccount account = findAccount(id);
        String email = request.email().trim().toLowerCase(Locale.ROOT);

        if (!account.getEmail().equalsIgnoreCase(email)
                && userAccountRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "That email address is already registered.");
        }

        String before = profileSnapshot(account);
        account.setFullName(request.fullName().trim());
        account.setEmail(email);
        account.setPhone(blankToNull(request.phone()));
        userAccountRepository.save(account);

        auditService.recordCurrent(AuditAction.USER_UPDATED, "UserAccount", account.getId(),
                before, profileSnapshot(account));
        return toDetail(account);
    }

    @Transactional
    public UserDetailResponse changeStatus(Long id, UserStatus newStatus) {
        rejectSelf(id, "SELF_STATUS_CHANGE_FORBIDDEN",
                "You cannot change the status of your own account.");
        UserAccount account = findAccount(id);
        if (account.getStatus() == newStatus) {
            return toDetail(account);
        }
        if (newStatus != UserStatus.ACTIVE) {
            ensureAnotherActiveAdministrator(account);
        }

        UserStatus previous = account.getStatus();
        account.setStatus(newStatus);
        if (newStatus == UserStatus.ACTIVE) {
            account.setFailedLoginAttempts(0);
            account.setLockedUntil(null);
        }
        userAccountRepository.save(account);

        auditService.recordCurrent(AuditAction.USER_STATUS_CHANGED, "UserAccount", account.getId(),
                previous.name(), newStatus.name());
        return toDetail(account);
    }

    @Transactional
    public UserDetailResponse replaceRoles(Long id, UpdateRolesRequest request) {
        rejectSelf(id, "SELF_ROLE_CHANGE_FORBIDDEN",
                "You cannot change the roles on your own account.");
        UserAccount account = findAccount(id);
        Set<RoleCode> requested = new LinkedHashSet<>(request.roles());

        boolean hasBeneficiaryProfile = beneficiaryRepository.existsByUserAccountId(id);
        if (hasBeneficiaryProfile && !requested.contains(RoleCode.BENEFICIARY)) {
            throw ApiException.conflict("BENEFICIARY_ROLE_REQUIRED",
                    "This account is linked to a beneficiary record and must keep the BENEFICIARY role.");
        }
        if (!hasBeneficiaryProfile && requested.contains(RoleCode.BENEFICIARY)) {
            throw ApiException.conflict("BENEFICIARY_ROLE_RESTRICTED",
                    "The BENEFICIARY role can only be assigned to an account linked to a beneficiary record.");
        }
        if (!requested.contains(RoleCode.ADMINISTRATOR)) {
            ensureAnotherActiveAdministrator(account);
        }

        Set<RoleCode> before = account.getRoleCodes();
        account.getRoles().clear();
        account.getRoles().addAll(resolveRoles(requested));
        userAccountRepository.save(account);

        auditService.recordCurrent(AuditAction.ROLE_ASSIGNED, "UserAccount", account.getId(),
                before.toString(), codesOf(account).toString());
        return toDetail(account);
    }

    @Transactional
    public TemporaryPasswordResponse resetPassword(Long id) {
        rejectSelf(id, "SELF_PASSWORD_RESET_FORBIDDEN",
                "Use the change-password form to change your own password.");
        UserAccount account = findAccount(id);

        String temporaryPassword = generateTemporaryPassword();
        account.setPasswordHash(passwordEncoder.encode(temporaryPassword));
        account.setPasswordChangedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        account.setMustChangePassword(true);
        account.setFailedLoginAttempts(0);
        account.setLockedUntil(null);
        if (account.getStatus() == UserStatus.LOCKED) {
            account.setStatus(UserStatus.ACTIVE);
        }
        userAccountRepository.save(account);

        auditService.recordCurrent(AuditAction.PASSWORD_RESET, "UserAccount", account.getId(),
                null, "Temporary password issued by an administrator");
        return new TemporaryPasswordResponse(account.getId(), temporaryPassword, true);
    }

    @Transactional(readOnly = true)
    public List<RoleResponse> roles() {
        return roleRepository.findAllByOrderByCodeAsc().stream()
                .map(role -> new RoleResponse(role.getCode(), role.getName(), role.getDescription()))
                .toList();
    }

    private UserAccount findAccount(Long id) {
        return userAccountRepository.findWithRolesById(id)
                .orElseThrow(() -> ApiException.notFound("No user account with id " + id + "."));
    }

    private void ensureAnotherActiveAdministrator(UserAccount account) {
        if (!account.hasRole(RoleCode.ADMINISTRATOR) || account.getStatus() != UserStatus.ACTIVE) {
            return;
        }
        long activeAdministrators = userAccountRepository.countByRoleAndStatus(
                RoleCode.ADMINISTRATOR, UserStatus.ACTIVE);
        if (activeAdministrators <= 1) {
            throw ApiException.conflict("LAST_ADMINISTRATOR",
                    "At least one active administrator must remain.");
        }
    }

    private static void rejectSelf(Long id, String code, String message) {
        AppUserDetails current = CurrentUser.require();
        if (current.getId().equals(id)) {
            throw ApiException.conflict(code, message);
        }
    }

    private Set<Role> resolveRoles(Set<RoleCode> codes) {
        Set<Role> roles = new LinkedHashSet<>();
        for (RoleCode code : codes) {
            Role role = roleRepository.findByCode(code)
                    .orElseThrow(() -> new IllegalStateException("Role " + code + " is not seeded."));
            roles.add(role);
        }
        return roles;
    }

    private UserSummaryResponse toSummary(UserAccount account) {
        return new UserSummaryResponse(
                account.getId(),
                account.getUsername(),
                account.getFullName(),
                account.getEmail(),
                account.getPhone(),
                account.getStatus(),
                roleNames(account),
                account.isMustChangePassword(),
                account.getLastLoginAt(),
                account.getCreatedAt());
    }

    private UserDetailResponse toDetail(UserAccount account) {
        Beneficiary beneficiary = beneficiaryRepository.findByUserAccountId(account.getId())
                .orElse(null);
        return new UserDetailResponse(
                account.getId(),
                account.getUsername(),
                account.getFullName(),
                account.getEmail(),
                account.getPhone(),
                account.getStatus(),
                roleNames(account),
                account.isMustChangePassword(),
                account.getFailedLoginAttempts(),
                account.getLockedUntil(),
                account.getLastLoginAt(),
                account.getPasswordChangedAt(),
                account.getCreatedAt(),
                account.getUpdatedAt(),
                beneficiary == null ? null : beneficiary.getId(),
                beneficiary == null ? null : beneficiary.getBeneficiaryCode());
    }

    private static Set<String> roleNames(UserAccount account) {
        return codesOf(account).stream().map(Enum::name)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }

    private static Set<RoleCode> codesOf(UserAccount account) {
        return account.getRoles().stream()
                .map(Role::getCode)
                .sorted(Comparator.comparingInt(Enum::ordinal))
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }

    private static String profileSnapshot(UserAccount account) {
        return "fullName=" + account.getFullName()
                + "; email=" + account.getEmail()
                + "; phone=" + account.getPhone();
    }

    private String generateTemporaryPassword() {
        List<Character> characters = new ArrayList<>(TEMPORARY_PASSWORD_LENGTH);
        characters.add(randomChar(UPPERCASE));
        characters.add(randomChar(LOWERCASE));
        characters.add(randomChar(DIGITS));
        characters.add(randomChar(SPECIAL));
        String all = UPPERCASE + LOWERCASE + DIGITS + SPECIAL;
        while (characters.size() < TEMPORARY_PASSWORD_LENGTH) {
            characters.add(randomChar(all));
        }
        Collections.shuffle(characters, secureRandom);
        StringBuilder password = new StringBuilder(TEMPORARY_PASSWORD_LENGTH);
        characters.forEach(password::append);
        return password.toString();
    }

    private char randomChar(String source) {
        return source.charAt(secureRandom.nextInt(source.length()));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}