package com.gsbms.controller;

import com.gsbms.dto.auth.ChangePasswordRequest;
import com.gsbms.dto.auth.LoginRequest;
import com.gsbms.dto.auth.MeResponse;
import com.gsbms.dto.auth.RegisterRequest;
import com.gsbms.exception.ApiException;
import com.gsbms.security.AppUserDetails;
import com.gsbms.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Session lifecycle endpoints. Sign-in and registration create a server-side
 * session; logout invalidates it. No token is ever exposed to JavaScript.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final SecurityContextRepository securityContextRepository;

    public AuthController(AuthService authService,
                          SecurityContextRepository securityContextRepository) {
        this.authService = authService;
        this.securityContextRepository = securityContextRepository;
    }

    @PostMapping("/login")
    public MeResponse login(@Valid @RequestBody LoginRequest request,
                            HttpServletRequest httpRequest,
                            HttpServletResponse httpResponse) {
        AuthService.LoginResult result = authService.login(request);
        establishSession(httpRequest, httpResponse, result.principal());
        return result.profile();
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public MeResponse register(@Valid @RequestBody RegisterRequest request,
                               HttpServletRequest httpRequest,
                               HttpServletResponse httpResponse) {
        AuthService.LoginResult result = authService.register(request);
        establishSession(httpRequest, httpResponse, result.principal());
        return result.profile();
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        authService.recordLogout();
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        new SecurityContextLogoutHandler().logout(request, response, authentication);
    }

    /**
     * Primes the readable XSRF-TOKEN cookie. The token value is deliberately
     * not echoed in the body; the browser reads the cookie and sends it back in
     * the X-XSRF-TOKEN header.
     */
    @GetMapping("/csrf")
    public Map<String, String> csrf(HttpServletRequest request) {
        CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (token == null) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "CSRF_UNAVAILABLE",
                    "A CSRF token could not be issued.");
        }
        token.getToken();
        return Map.of("headerName", token.getHeaderName(),
                "parameterName", token.getParameterName());
    }

    @GetMapping("/registration-status")
    public Map<String, Boolean> registrationStatus() {
        return Map.of("enabled", authService.selfRegistrationEnabled());
    }

    @GetMapping("/me")
    public MeResponse me(@AuthenticationPrincipal AppUserDetails principal) {
        if (principal == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                    "Authentication is required to access this resource.");
        }
        return authService.me(principal.getId());
    }

    @PostMapping("/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal AppUserDetails principal,
                               @Valid @RequestBody ChangePasswordRequest request,
                               HttpServletRequest httpRequest,
                               HttpServletResponse httpResponse) {
        if (principal == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                    "Authentication is required to access this resource.");
        }
        AppUserDetails updated = authService.changePassword(principal.getId(), request);
        refreshAuthentication(httpRequest, httpResponse, updated);
    }

    private void establishSession(HttpServletRequest request, HttpServletResponse response,
                                  AppUserDetails principal) {
        request.getSession(true);
        request.changeSessionId();
        refreshAuthentication(request, response, principal);
    }

    private void refreshAuthentication(HttpServletRequest request, HttpServletResponse response,
                                       AppUserDetails principal) {
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }
}