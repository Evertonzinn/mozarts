package br.com.mozarts.identity;

import java.io.IOException;
import java.util.List;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class SessionAuthenticationFilter extends OncePerRequestFilter {
    public static final String COOKIE = "MOZART_SESSION";
    private final IdentityService identity;
    public SessionAuthenticationFilter(IdentityService identity) { this.identity=identity; }

    public static String token(HttpServletRequest request) {
        if (request.getCookies() == null) return null;
        String token = null;
        for (Cookie cookie : request.getCookies()) {
            if (COOKIE.equals(cookie.getName())) {
                if (token != null) return null;
                token = cookie.getValue();
            }
        }
        return token;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
        throws IOException, ServletException {
        // Public probes must report availability even if a stale cookie is sent.
        String path=request.getServletPath();
        if (!path.equals("/api/actuator/health") && !path.equals("/api/v1/status")) {
            identity.resolve(token(request)).ifPresent(account -> {
                var auth=UsernamePasswordAuthenticationToken.authenticated(account,null,
                    account.role().equals("ADMIN")
                        ? List.of(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("iam:read"), new SimpleGrantedAuthority("iam:manage"))
                        : List.of(new SimpleGrantedAuthority("ROLE_STAFF")));
                var context=SecurityContextHolder.createEmptyContext();
                context.setAuthentication(auth);
                SecurityContextHolder.setContext(context);
            });
        }
        chain.doFilter(request,response);
    }
}
