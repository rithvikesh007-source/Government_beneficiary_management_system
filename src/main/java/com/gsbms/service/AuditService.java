package com.gsbms.service;

import com.gsbms.domain.enums.AuditAction;
import com.gsbms.entity.AuditEvent;
import com.gsbms.entity.UserAccount;
import com.gsbms.repository.AuditEventRepository;
import com.gsbms.repository.UserAccountRepository;
import com.gsbms.security.AppUserDetails;
import com.gsbms.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Writes append-only audit rows for security-relevant actions. Actors are
 * resolved from the current security context unless an explicit identity is
 * supplied (sign-in failures happen before a security context exists).
 */
@Service
public class AuditService {

    private static final int USER_AGENT_MAX = 255;

    private final AuditEventRepository auditEventRepository;
    private final UserAccountRepository userAccountRepository;

    public AuditService(AuditEventRepository auditEventRepository,
                        UserAccountRepository userAccountRepository) {
        this.auditEventRepository = auditEventRepository;
        this.userAccountRepository = userAccountRepository;
    }

    public void recordCurrent(AuditAction action, String entityType, Object entityId,
                              String oldValue, String newValue) {
        AppUserDetails principal = CurrentUser.getOrNull();
        if (principal == null) {
            recordAnonymous("anonymous", action, entityType, entityId, oldValue, newValue);
            return;
        }
        record(principal.getId(), principal.getUsername(), action, entityType, entityId,
                oldValue, newValue);
    }

    public void record(UserAccount actor, AuditAction action, String entityType, Object entityId,
                       String oldValue, String newValue) {
        if (actor == null) {
            recordAnonymous("system", action, entityType, entityId, oldValue, newValue);
            return;
        }
        record(actor.getId(), actor.getUsername(), action, entityType, entityId, oldValue, newValue);
    }

    public void recordAnonymous(String actorUsername, AuditAction action, String entityType,
                                Object entityId, String oldValue, String newValue) {
        record(null, actorUsername == null ? "anonymous" : actorUsername, action, entityType,
                entityId, oldValue, newValue);
    }

    public void record(Long actorId, String actorUsername, AuditAction action, String entityType,
                       Object entityId, String oldValue, String newValue) {
        UserAccount actor = actorId == null ? null
                : userAccountRepository.findById(actorId).orElse(null);
        String[] requestInfo = requestInfo();
        AuditEvent event = new AuditEvent(actor, actorUsername, action, entityType,
                entityId == null ? null : String.valueOf(entityId), oldValue, newValue,
                requestInfo[0], requestInfo[1]);
        auditEventRepository.save(event);
    }

    private static String[] requestInfo() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes servletAttributes)) {
            return new String[]{null, null};
        }
        HttpServletRequest request = servletAttributes.getRequest();
        String forwarded = request.getHeader("X-Forwarded-For");
        String ip = forwarded == null || forwarded.isBlank()
                ? request.getRemoteAddr()
                : forwarded.split(",")[0].trim();
        String userAgent = request.getHeader("User-Agent");
        if (userAgent != null && userAgent.length() > USER_AGENT_MAX) {
            userAgent = userAgent.substring(0, USER_AGENT_MAX);
        }
        return new String[]{ip, userAgent};
    }
}