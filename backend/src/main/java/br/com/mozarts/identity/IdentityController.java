package br.com.mozarts.identity;

import java.time.Duration;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@ConditionalOnWebApplication(type=ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/auth")
public class IdentityController {
    private final IdentityService identity;
    private final CookieCsrfTokenRepository csrf;
    private final boolean secure;
    public IdentityController(IdentityService identity,CookieCsrfTokenRepository csrf,
        @Value("${mozart.iam.secure-cookies:true}") boolean secure) {
        this.identity=identity;this.csrf=csrf;this.secure=secure;
    }
    public record LoginRequest(@NotBlank @Email @Size(max=254) String email,
                               @NotBlank @Size(max=72) String password) {}
    public record CsrfResponse(String headerName,String token) {}

    @GetMapping("/csrf")
    public CsrfResponse csrf(HttpServletRequest request) {
        CsrfToken token=(CsrfToken)request.getAttribute(CsrfToken.class.getName());
        return new CsrfResponse(token.getHeaderName(),token.getToken());
    }

    @PostMapping("/login")
    public IdentityService.Account login(@Valid @RequestBody LoginRequest input,
        HttpServletRequest request,HttpServletResponse response) {
        if (!identity.allowAttempt(input.email()))
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Tente novamente mais tarde.");
        var login=identity.login(input.email(),input.password())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Credenciais inválidas."));
        String old=SessionAuthenticationFilter.token(request);
        if (old != null && old.matches("[A-Za-z0-9_-]{43}")) {
            identity.resolve(old).ifPresent(account -> identity.logout(old,account.id()));
        }
        cookie(response,login.token(),Duration.ofHours(8));
        csrf.saveToken(null,request,response);
        return login.account();
    }

    @GetMapping("/me")
    public IdentityService.Account me(@AuthenticationPrincipal IdentityService.Account account) { return account; }

    // Real server-side role gate; operational administration is deferred.
    @GetMapping("/admin/check")
    public ResponseEntity<Void> adminCheck() { return ResponseEntity.noContent().build(); }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal IdentityService.Account account,
        HttpServletRequest request,HttpServletResponse response) {
        identity.logout(SessionAuthenticationFilter.token(request),account.id());
        cookie(response,"",Duration.ZERO);
        csrf.saveToken(null,request,response);
        return ResponseEntity.noContent().build();
    }

    private void cookie(HttpServletResponse response,String token,Duration age) {
        response.addHeader(HttpHeaders.SET_COOKIE,ResponseCookie.from(SessionAuthenticationFilter.COOKIE,token)
            .httpOnly(true).secure(secure).sameSite("Strict").path("/api").maxAge(age).build().toString());
    }
}
