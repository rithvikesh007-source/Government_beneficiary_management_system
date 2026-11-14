package com.gsbms.service;

import com.gsbms.domain.enums.AuditAction;
import com.gsbms.entity.UserAccount;
import com.gsbms.repository.SystemSettingRepository;
import com.gsbms.repository.UserAccountRepository;
import com.gsbms.security.AppUserDetails;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tracks sign-in outcomes. Successful sign-ins reset the failure counter;
 * repeated bad passwords create a temporary lock. Counters are committed in a
 * separate transaction so a failed sign-in is never rolled back.
 */
@Component
public class AuthenticationEventsListener {

    private static final Logger log = LoggerFactory.getLogger(AuthenticationEventsListener.class);

    public static final String MAX_FAILED_LOGINS_SETTING = "security.max.failed.logins";
    public static final String LOCK_DURATION_SETTING = "security.lock.duration.minutes";

    private final UserAccountRepository userAccountRepository;
    private final SystemSettingRepository systemSettingRepository;
    private final AuditService auditService;

    public AuthenticationEventsListener(UserAccountRepository userAccountRepository,
                                        SystemSettingRepository systemSettingRepository,
                                        AuditService auditService) {
        this.userAccountRepository = userAccountRepository;
        this.systemSettingRepository = systemSettingRepository;
        this.auditService = auditService;
    }

    @EventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onSuccess(AuthenticationSuccessEvent event) {
        if (!(event.getAuthentication().getPrincipal() instanceof AppUserDetails principal)) {
            return;
        }
        userAccountRepository.findById(principal.getId()).ifPresent(account -> {
            account.setFailedLoginAttempts(0);
            account.setLockedUntil(null);
            account.setLastLoginAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
            userAccountRepository.save(account);
            auditService.record(account.getId(), account.getUsername(), AuditAction.USER_LOGIN,
                    "UserAccount", account.getId(), null, "Successful sign-in");
        });
    }

    @EventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onBadCredentials(AuthenticationFailureBadCredentialsEvent event) {
        String username = event.getAuthentication().getName();
        UserAccount account = userAccountRepository.findWithRolesByUsername(username).orElse(null);

        if (account == null) {
            auditService.recordAnonymous(username, AuditAction.LOGIN_FAILED, "UserAccount",
                    null, null, "Unknown username");
            return;
        }

        Instant now = Instant.now();
        int maxAttempts = intSetting(MAX_FAILED_LOGINS_SETTING, 5, 1, 20);
        int lockMinutes = intSetting(LOCK_DURATION_SETTING, 15, 1, 1440);

        int attempts = account.getFailedLoginAttempts();
        if (account.getLockedUntil() != null && !account.getLockedUntil().isAfter(now)) {
            attempts = 0;
        }
        attempts++;
        account.setFailedLoginAttempts(attempts);

        String detail;
        if (attempts >= maxAttempts) {
            account.setLockedUntil(now.plus(lockMinutes, ChronoUnit.MINUTES));
            detail = "Invalid password; account temporarily locked after " + attempts
                    + " failed attempts";
            log.warn("Temporary lock applied to account '{}' after {} failed sign-in attempts.",
                    account.getUsername(), attempts);
        } else {
            detail = "Invalid password; failed attempt " + attempts + " of " + maxAttempts;
        }

        userAccountRepository.save(account);
        auditService.record(account.getId(), account.getUsername(), AuditAction.LOGIN_FAILED,
                "UserAccount", account.getId(), null, detail);
    }

    @EventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onOtherFailure(AbstractAuthenticationFailureEvent event) {
        if (event instanceof AuthenticationFailureBadCredentialsEvent) {
            return;
        }
        String username = event.getAuthentication().getName();
        auditService.recordAnonymous(username, AuditAction.LOGIN_FAILED, "UserAccount",
                null, null, "Sign-in rejected: " + event.getClass().getSimpleName());
    }

    private int intSetting(String key, int fallback, int minimum, int maximum) {
        int value = systemSettingRepository.findById(key)
                .map(setting -> {
                    try {
                        return Integer.parseInt(setting.getSettingValue().trim());
                    } catch (NumberFormatException ex) {
                        return fallback;
                    }
                })
                .orElse(fallback);
        return Math.min(Math.max(value, minimum), maximum);
    }
}