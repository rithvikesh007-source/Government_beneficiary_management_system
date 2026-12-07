package com.gsbms.config;

import com.gsbms.security.CsrfCookieFilter;
import com.gsbms.security.RestAccessDeniedHandler;
import com.gsbms.security.RestAuthenticationEntryPoint;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DefaultAuthenticationEventPublisher;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

/**
 * Central security configuration.
 *
 * <p>Session-based authentication with a database-backed principal, CSRF
 * protection using a readable token cookie, role-scoped page access and JSON
 * 401/403 responses for API callers. Sign-in, registration and password
 * changes are implemented by {@code AuthController}.</p>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    /** Static assets and the public sign-in/registration/status pages. */
    private static final String[] PUBLIC_PATHS = {
            "/", "/index.html", "/register.html", "/status.html", "/favicon.ico", "/error",
            "/robots.txt", "/css/**", "/js/**", "/assets/**",
            "/pages/shared/403.html", "/pages/shared/404.html"
    };

    private final boolean pageAccessEnabled;

    public SecurityConfig(@Value("${app.page-access.enabled:true}") boolean pageAccessEnabled) {
        this.pageAccessEnabled = pageAccessEnabled;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public AuthenticationManager authenticationManager(UserDetailsService userDetailsService,
                                                       PasswordEncoder passwordEncoder,
                                                       ApplicationEventPublisher eventPublisher) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        provider.setHideUserNotFoundExceptions(true);

        ProviderManager manager = new ProviderManager(provider);
        manager.setAuthenticationEventPublisher(new DefaultAuthenticationEventPublisher(eventPublisher));
        return manager;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SecurityContextRepository securityContextRepository,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler) throws Exception {

        CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepository.setCookiePath("/");

        http
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfRepository)
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(PUBLIC_PATHS).permitAll()
                            .requestMatchers(HttpMethod.GET, "/api/health", "/api/auth/csrf",
                                    "/api/auth/registration-status").permitAll()
                            .requestMatchers(HttpMethod.GET, "/v3/api-docs/**",
                                    "/swagger-ui/**", "/swagger-ui.html").permitAll()
                            .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/register")
                            .permitAll();

                    if (pageAccessEnabled) {
                        auth.requestMatchers("/pages/admin/**").hasRole("ADMINISTRATOR")
                                .requestMatchers("/pages/beneficiary/**").hasRole("BENEFICIARY")
                                .requestMatchers("/pages/deo/**").hasRole("DATA_ENTRY_OPERATOR")
                                .requestMatchers("/pages/verifier/**").hasRole("VERIFIER")
                                .requestMatchers("/pages/officer/**").hasRole("SCHEME_OFFICER")
                                .requestMatchers("/pages/disbursement/**").hasRole("DISBURSEMENT_OFFICER")
                                .requestMatchers("/pages/reports/**").hasRole("REPORT_OFFICER")
                                .requestMatchers("/pages/shared/reports.html").hasAnyRole(
                                        "ADMINISTRATOR", "REPORT_OFFICER", "DATA_ENTRY_OPERATOR",
                                        "VERIFIER", "SCHEME_OFFICER", "DISBURSEMENT_OFFICER")
                                .requestMatchers("/pages/shared/**", "/app.html").authenticated();
                    }

                    auth.requestMatchers("/api/**").authenticated()
                            .anyRequest().authenticated();
                })
                .securityContext(context -> context
                        .securityContextRepository(securityContextRepository))
                .sessionManagement(session -> session
                        .sessionFixation(fixation -> fixation.migrateSession()))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .headers(headers -> headers
                        .frameOptions(frame -> frame.deny())
                        .referrerPolicy(referrer -> referrer
                                .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.SAME_ORIGIN))
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; script-src 'self'; style-src 'self'; "
                                        + "img-src 'self' data:; font-src 'self'; "
                                        + "connect-src 'self'; form-action 'self'; "
                                        + "frame-ancestors 'none'; base-uri 'self'")))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .addFilterAfter(new CsrfCookieFilter(), BasicAuthenticationFilter.class);

        return http.build();
    }
}