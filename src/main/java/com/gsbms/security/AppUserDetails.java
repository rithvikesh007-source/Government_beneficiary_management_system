package com.gsbms.security;

import com.gsbms.domain.enums.RoleCode;
import com.gsbms.domain.enums.UserStatus;
import com.gsbms.entity.Role;
import com.gsbms.entity.UserAccount;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Authenticated principal built from the database. Roles are translated to
 * {@code ROLE_<CODE>} authorities exactly once, at authentication time, so the
 * rest of the application never works with raw role names.
 */
public class AppUserDetails implements UserDetails {

    private final Long id;
    private final String username;
    private final String passwordHash;
    private final String email;
    private final String fullName;
    private final String phone;
    private final UserStatus status;
    private final boolean mustChangePassword;
    private final Instant lockedUntil;
    private final Instant lastLoginAt;
    private final Set<RoleCode> roles;
    private final List<GrantedAuthority> authorities;

    private AppUserDetails(UserAccount user) {
        this.id = user.getId();
        this.username = user.getUsername();
        this.passwordHash = user.getPasswordHash();
        this.email = user.getEmail();
        this.fullName = user.getFullName();
        this.phone = user.getPhone();
        this.status = user.getStatus();
        this.mustChangePassword = user.isMustChangePassword();
        this.lockedUntil = user.getLockedUntil();
        this.lastLoginAt = user.getLastLoginAt();
        this.roles = user.getRoles().stream()
                .map(Role::getCode)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        this.authorities = this.roles.stream()
                .map(code -> (GrantedAuthority) new SimpleGrantedAuthority(code.authority()))
                .toList();
    }

    public static AppUserDetails from(UserAccount user) {
        return new AppUserDetails(user);
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getFullName() {
        return fullName;
    }

    public String getPhone() {
        return phone;
    }

    public UserStatus getStatus() {
        return status;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public Set<RoleCode> getRoles() {
        return roles;
    }

    public boolean hasRole(RoleCode role) {
        return roles.contains(role);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        if (status == UserStatus.LOCKED) {
            return false;
        }
        return lockedUntil == null || !lockedUntil.isAfter(Instant.now());
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return status != UserStatus.INACTIVE;
    }
}