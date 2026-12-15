package br.com.mozarts.identity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@ConditionalOnWebApplication(type=ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/auth/password")
public class PasswordRecoveryController {
    private final PasswordRecoveryService recovery;
    private final RecoveryMailDispatcher mail;
    public PasswordRecoveryController(PasswordRecoveryService recovery,RecoveryMailDispatcher mail) {
        this.recovery=recovery;this.mail=mail;
    }
    public record ForgotRequest(@NotBlank @Email @Size(max=254) String email) {}
    public record ResetRequest(@NotBlank @Size(min=43,max=43) String code,
        @NotBlank @Size(min=14,max=72) String password) {}
    public record Accepted(String message) {}

    @PostMapping("/forgot")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Accepted forgot(@Valid @RequestBody ForgotRequest input) {
        if(!mail.enabled()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
            "Recuperação por e-mail ainda não configurada.");
        if(recovery.allowRequest(input.email())) mail.submit(input.email());
        return new Accepted("Se houver uma conta elegível, enviaremos as instruções por e-mail.");
    }

    @PostMapping("/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@Valid @RequestBody ResetRequest input) {
        recovery.reset(input.code(),input.password());
    }
}
