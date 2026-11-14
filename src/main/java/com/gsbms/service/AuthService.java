package com.gsbms.service;

import com.gsbms.domain.enums.AuditAction;
import com.gsbms.domain.enums.RoleCode;
import com.gsbms.dto.auth.ChangePasswordRequest;
import com.gsbms.dto.auth.LoginRequest;
import com.gsbms.dto.auth.MeResponse;
import com.gsbms.dto.auth.RegisterRequest;
import com.gsbms.entity.Beneficiary;
import com.gsbms.entity.Role;
import com.gsbms.entity.UserAccount;
import com.gsbms.exception.ApiException;
import com.gsbms.repository.BeneficiaryRepository;
import com.gsbms.repository.RoleRepository;
import com.gsbms.repository.SystemSettingRepository;
import com.gsbms.repository.UserAccountRepository;
import com.gsbms.security.AppUserDetails;
import com.gsbms.security.CurrentUser;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.Year;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sign-in, public beneficiary registration and self-service password changes.
 * Every operation that changes credentials writes an audit row.
 */
@Service
public class AuthService {

    public static final String SELF_REGISTRATION_SETTING = "auth.self-registration-enabled";

    private final AuthenticationManager authenticationManager;
    private final UserAccountRepository userAccountRepository;
    private final BeneficiaryRepository beneficiaryRepository;
    private final RoleRepository roleRepository;
    private final SystemSettingRepository systemSettingRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final AuditService auditService;

    public AuthService(AuthenticationManager authenticationManager,
                       UserAccountRepository userAccountRepository,
                       BeneficiaryRepository beneficiaryRepository,
                       RoleRepository roleRepository,
                       SystemSettingRepository systemSettingRepository,
                       PasswordEncoder passwordEncoder,
                       PasswordPolicy passwordPolicy,
                       AuditService auditService) {
        this.authenticationManager = authenticationManager;
        this.userAccountRepository = userAccountRepository;
        this.beneficiaryRepository = beneficiaryRepository;
        this.roleRepository = roleRepository;
        this.systemSettingRepository = systemSettingRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.auditService = auditService;
    }

    /** Result of a successful sign-in or registration. */
    public record LoginResult(AppUserDetails principal, MeResponse profile) {
    }

    public LoginResult login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username().trim(), request.password()));
        AppUserDetails principal = (AppUserDetails) authentication.getPrincipal();
        return new LoginResult(principal, me(principal.getId()));
    }

    @Transactional
    public LoginResult register(RegisterRequest request) {
        if (!selfRegistrationEnabled()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "REGISTRATION_DISABLED",
                    "Beneficiary self-registration is currently disabled. Contact an administrator.");
        }

        String username = request.username().trim();
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userAccountRepository.existsByUsernameIgnoreCase(username)) {
            throw ApiException.conflict("USERNAME_TAKEN", "That username is already in use.");
        }
        if (userAccountRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "That email address is already registered.");
        }

        passwordPolicy.validate(username, request.password(), request.confirmPassword(),
                "password", "confirmPassword");

        int age = Period.between(request.dateOfBirth(), LocalDate.now(ZoneOffset.UTC)).getYears();
        if (age < 0 || age > 120) {
            throw ApiException.badRequest("INVALID_DATE_OF_BIRTH",
                    "Date of birth must correspond to an age between 0 and 120 years.");
        }

        Role beneficiaryRole = roleRepository.findByCode(RoleCode.BENEFICIARY)
                .orElseThrow(() -> new IllegalStateException("BENEFICIARY role is not seeded."));

        UserAccount account = new UserAccount(username, email,
                passwordEncoder.encode(request.password()), request.fullName().trim());
        account.setPhone(request.phone());
        account.addRole(beneficiaryRole);
        account.setPasswordChangedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        account = userAccountRepository.save(account);

        Beneficiary beneficiary = new Beneficiary(nextBeneficiaryCode(),
                request.fullName().trim(), request.dateOfBirth());
        beneficiary.setGender(request.gender());
        beneficiary.setPhone(request.phone());
        beneficiary.setEmail(email);
        beneficiary.setAddressLine(request.addressLine().trim());
        beneficiary.setDistrict(request.district().trim());
        beneficiary.setState(request.state().trim());
        beneficiary.setPincode(request.pincode());
        beneficiary.setAnnualIncome(request.annualIncome());
        beneficiary.setCategory(request.category());
        beneficiary.setOccupation(blankToNull(request.occupation()));
        beneficiary.setUserAccount(account);
        beneficiary.setCreatedBy(account);
        beneficiary.setRegisteredAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        beneficiaryRepository.save(beneficiary);

        auditService.record(account, AuditAction.USER_CREATED, "UserAccount", account.getId(),
                null, account.getUsername());
        auditService.record(account, AuditAction.BENEFICIARY_CREATED, "Beneficiary",
                beneficiary.getId(), null, beneficiary.getBeneficiaryCode());

        return new LoginResult(AppUserDetails.from(account), toMe(account, beneficiary));
    }

    @Transactional(readOnly = true)
    public MeResponse me(Long userId) {
        UserAccount account = userAccountRepository.findWithRolesById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                        "The session account no longer exists."));
        Beneficiary beneficiary = beneficiaryRepository.findByUserAccountId(userId).orElse(null);
        return toMe(account, beneficiary);
    }

    @Transactional
    public AppUserDetails changePassword(Long userId, ChangePasswordRequest request) {
        UserAccount account = userAccountRepository.findWithRolesById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                        "The session account no longer exists."));

        if (!passwordEncoder.matches(request.currentPassword(), account.getPasswordHash())) {
            throw ApiException.badRequest("CURRENT_PASSWORD_INVALID",
                    "The current password is incorrect.");
        }
        if (passwordEncoder.matches(request.newPassword(), account.getPasswordHash())) {
            throw ApiException.badRequest("PASSWORD_REUSED",
                    "Choose a new password that differs from the current password.");
        }

        passwordPolicy.validate(account.getUsername(), request.newPassword(),
                request.confirmNewPassword(), "newPassword", "confirmNewPassword");

        account.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        account.setPasswordChangedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        account.setMustChangePassword(false);
        account.setFailedLoginAttempts(0);
        account.setLockedUntil(null);
        userAccountRepository.save(account);

        auditService.record(account, AuditAction.PASSWORD_CHANGED, "UserAccount", account.getId(),
                null, "Password changed by the account owner");
        return AppUserDetails.from(account);
    }

    public void recordLogout() {
        AppUserDetails principal = CurrentUser.getOrNull();
        if (principal != null) {
            auditService.record(principal.getId(), principal.getUsername(), AuditAction.USER_LOGOUT,
                    "UserAccount", principal.getId(), null, "Session ended by the user");
        }
    }

    @Transactional(readOnly = true)
    public boolean selfRegistrationEnabled() {
        return systemSettingRepository.findById(SELF_REGISTRATION_SETTING)
                .map(setting -> Boolean.parseBoolean(setting.getSettingValue()))
                .orElse(true);
    }

    private String nextBeneficiaryCode() {
        int year = Year.now(ZoneOffset.UTC).getValue();
        String prefix = "BEN-" + year + "-";
        long existing = beneficiaryRepository.countByBeneficiaryCodeStartingWith(prefix);
        for (long sequence = existing + 1; sequence < existing + 10_000; sequence++) {
            String candidate = String.format(Locale.ROOT, "BEN-%d-%04d", year, sequence);
            if (!beneficiaryRepository.existsByBeneficiaryCode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to allocate a beneficiary code for " + year);
    }

    private static MeResponse toMe(UserAccount account, Beneficiary beneficiary) {
        Set<String> roles = account.getRoles().stream()
                .map(Role::getCode)
                .sorted(Comparator.comparingInt(Enum::ordinal))
                .map(Enum::name)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        return new MeResponse(
                account.getId(),
                account.getUsername(),
                account.getEmail(),
                account.getFullName(),
                account.getPhone(),
                account.getStatus(),
                roles,
                account.isMustChangePassword(),
                account.getLastLoginAt(),
                beneficiary == null ? null : beneficiary.getId(),
                beneficiary == null ? null : beneficiary.getBeneficiaryCode());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}