package br.com.mozarts.platform.security;

import java.io.IOException;
import jakarta.servlet.http.HttpServletResponse;
import br.com.mozarts.identity.IdentityService;
import br.com.mozarts.identity.SessionAuthenticationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

@Configuration
@ConditionalOnWebApplication(type=ConditionalOnWebApplication.Type.SERVLET)
public class SecurityConfiguration {
    @Bean UserDetailsService users() { return new InMemoryUserDetailsManager(); }

    @Bean CookieCsrfTokenRepository csrfRepository(@Value("${mozart.iam.secure-cookies:true}") boolean secure) {
        var repository=new CookieCsrfTokenRepository();
        repository.setCookieCustomizer(c -> c.httpOnly(true).secure(secure).sameSite("Strict").path("/api"));
        return repository;
    }

    @Bean SecurityFilterChain security(HttpSecurity http,IdentityService identity,CookieCsrfTokenRepository csrf) throws Exception {
        return http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/api/v1/status", "/api/actuator/health", "/api/v1/auth/csrf").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/login", "/api/v1/auth/accept-invite",
                    "/api/v1/auth/password/forgot", "/api/v1/auth/password/reset").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/iam/accounts", "/api/v1/iam/invitations").hasAuthority("iam:read")
                .requestMatchers(HttpMethod.POST, "/api/v1/iam/invitations", "/api/v1/iam/invitations/*/cancel",
                    "/api/v1/iam/accounts/*/state", "/api/v1/iam/accounts/*/revoke-sessions").hasAuthority("iam:manage")
                .requestMatchers(HttpMethod.POST, "/api/v1/public/proposal/view", "/api/v1/public/proposal/accept").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/commercial/proposals/*/share").hasAuthority("commercial:manage")
                .requestMatchers(HttpMethod.GET, "/api/v1/public/briefing/status").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/public/briefing").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/crm/leads", "/api/v1/crm/metrics", "/api/v1/crm/leads/*/history").hasAuthority("crm:read")
                .requestMatchers(HttpMethod.GET, "/api/v1/crm/owners").hasAuthority("crm:assign")
                .requestMatchers(HttpMethod.POST, "/api/v1/crm/leads", "/api/v1/crm/leads/*/update", "/api/v1/crm/leads/*/note").hasAuthority("crm:manage")
                .requestMatchers(HttpMethod.POST, "/api/v1/crm/leads/*/convert").hasAuthority("crm:convert")
                .requestMatchers(HttpMethod.GET, "/api/v1/ops/customers", "/api/v1/ops/customers/*/history", "/api/v1/ops/owners").hasAuthority("clients:manage")
                .requestMatchers(HttpMethod.POST, "/api/v1/ops/customers", "/api/v1/ops/customers/*/update").hasAuthority("clients:manage")
                .requestMatchers(HttpMethod.GET, "/api/v1/ops/projects", "/api/v1/ops/projects/*", "/api/v1/ops/projects/*/tasks", "/api/v1/ops/projects/*/history", "/api/v1/ops/tasks/*/deliverables", "/api/v1/ops/metrics").hasAuthority("projects:read")
                .requestMatchers(HttpMethod.POST, "/api/v1/ops/projects", "/api/v1/ops/projects/*/update", "/api/v1/ops/projects/*/tasks", "/api/v1/ops/tasks/*/update").hasAuthority("projects:manage")
                .requestMatchers(HttpMethod.POST, "/api/v1/ops/tasks/*/status", "/api/v1/ops/tasks/*/deliverables").hasAuthority("tasks:work")
                .requestMatchers(HttpMethod.POST, "/api/v1/ops/deliverables/*/review").hasAuthority("deliverables:review")
                .requestMatchers(HttpMethod.GET, "/api/v1/commercial/catalog", "/api/v1/commercial/proposals", "/api/v1/commercial/proposals/*", "/api/v1/commercial/proposals/*/pdf", "/api/v1/commercial/proposals/*/history", "/api/v1/commercial/contracts").hasAuthority("commercial:manage")
                .requestMatchers(HttpMethod.POST, "/api/v1/commercial/catalog", "/api/v1/commercial/catalog/*/update", "/api/v1/commercial/proposals", "/api/v1/commercial/proposals/*/revision", "/api/v1/commercial/proposals/*/decision", "/api/v1/commercial/proposals/*/send", "/api/v1/commercial/contracts", "/api/v1/commercial/contracts/generated", "/api/v1/commercial/proposals/*/contract-draft", "/api/v1/commercial/contracts/*/state").hasAuthority("commercial:manage")
                .requestMatchers(HttpMethod.GET, "/api/v1/finance/summary", "/api/v1/finance/entries", "/api/v1/finance/categories", "/api/v1/finance/contracts", "/api/v1/finance/entries/*/history", "/api/v1/finance/cash-flow", "/api/v1/finance/results").hasAuthority("finance:manage")
                .requestMatchers(HttpMethod.POST, "/api/v1/finance/categories", "/api/v1/finance/entries", "/api/v1/finance/contracts/*/schedule", "/api/v1/finance/entries/*/settle", "/api/v1/finance/entries/*/reverse", "/api/v1/finance/entries/*/cancel").hasAuthority("finance:manage")
                .requestMatchers(HttpMethod.GET, "/api/v1/workspace/capabilities").hasAuthority("workspace:read")
                .requestMatchers(HttpMethod.GET, "/api/v1/workspace/dashboard").hasAuthority("dashboard:read")
                .requestMatchers(HttpMethod.GET, "/api/v1/workspace/settings").hasAuthority("settings:read")
                .requestMatchers(HttpMethod.POST, "/api/v1/workspace/settings").hasAuthority("settings:manage")
                .requestMatchers(HttpMethod.GET, "/api/v1/workspace/audit").hasAuthority("audit:read")
                .requestMatchers(HttpMethod.GET, "/api/v1/workspace/notifications").hasAuthority("notification:read")
                .requestMatchers(HttpMethod.POST, "/api/v1/workspace/notifications/*/read").hasAuthority("notification:manage")
                .requestMatchers(HttpMethod.POST, "/api/v1/workspace/profile").hasAuthority("profile:manage")
                .requestMatchers(HttpMethod.GET, "/api/v1/auth/admin/check").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/v1/auth/me").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/logout").authenticated()
                .anyRequest().denyAll())
            .csrf(c -> c.csrfTokenRepository(csrf))
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .requestCache(c -> c.disable())
            .formLogin(c -> c.disable())
            .httpBasic(c -> c.disable())
            .logout(c -> c.disable())
            .addFilterBefore(new SessionAuthenticationFilter(identity),AnonymousAuthenticationFilter.class)
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req,res,ex) -> forbidden(res))
                .accessDeniedHandler((req,res,ex) -> forbidden(res)))
            .build();
    }

    private static void forbidden(HttpServletResponse response) throws IOException {
        response.setStatus(403);
        response.setContentType("application/problem+json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("""
            {"type":"about:blank","title":"Acesso negado","status":403}
            """);
    }
}
