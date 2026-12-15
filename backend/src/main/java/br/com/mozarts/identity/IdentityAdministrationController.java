package br.com.mozarts.identity;

import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@ConditionalOnWebApplication(type=ConditionalOnWebApplication.Type.SERVLET)
public class IdentityAdministrationController {
    private final IdentityAdministrationService service;
    public IdentityAdministrationController(IdentityAdministrationService service) { this.service=service; }
    public record InviteRequest(@NotBlank @Email @Size(max=254) String email,
        @NotBlank @Size(max=120) String displayName,@NotBlank @Pattern(regexp="ADMIN|STAFF") String role) {}
    public record AcceptRequest(@NotBlank @Size(min=43,max=43) String code,
        @NotBlank @Size(min=14,max=72) String password) {}
    public record StateRequest(@NotNull Boolean active) {}

    private int offset(int page) {
        if(page<0 || page>10000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Página inválida.");
        return page*50;
    }
    @GetMapping("/api/v1/iam/accounts")
    public IdentityAdministrationService.Page<IdentityAdministrationService.AccountView> accounts(
        @AuthenticationPrincipal IdentityService.Account actor,@RequestParam(defaultValue="0") int page) {
        return service.accounts(actor.id(),offset(page));
    }
    @GetMapping("/api/v1/iam/invitations")
    public IdentityAdministrationService.Page<IdentityAdministrationService.InvitationView> invitations(
        @AuthenticationPrincipal IdentityService.Account actor,@RequestParam(defaultValue="0") int page) {
        return service.invitations(actor.id(),offset(page));
    }
    @PostMapping("/api/v1/iam/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    public IdentityAdministrationService.IssuedInvite invite(@AuthenticationPrincipal IdentityService.Account actor,
        @Valid @RequestBody InviteRequest input) {
        return service.invite(actor.id(),input.email(),input.displayName(),input.role());
    }
    @PostMapping("/api/v1/auth/accept-invite")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void accept(@Valid @RequestBody AcceptRequest input) { service.accept(input.code(),input.password()); }
    @PostMapping("/api/v1/iam/invitations/{id}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@AuthenticationPrincipal IdentityService.Account actor,@PathVariable UUID id) { service.cancel(actor.id(),id); }
    @PostMapping("/api/v1/iam/accounts/{id}/state")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void state(@AuthenticationPrincipal IdentityService.Account actor,@PathVariable UUID id,
        @Valid @RequestBody StateRequest input) { service.state(actor.id(),id,input.active()); }
    @PostMapping("/api/v1/iam/accounts/{id}/revoke-sessions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@AuthenticationPrincipal IdentityService.Account actor,@PathVariable UUID id) { service.revoke(actor.id(),id); }
}
