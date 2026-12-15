package br.com.mozarts.workspace;

import br.com.mozarts.identity.IdentityService;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/workspace")
public class WorkspaceController {
    private final WorkspaceService service;
    public WorkspaceController(WorkspaceService service) {this.service=service;}
    public record SettingsRequest(@NotBlank @Size(max=120) String displayName,
        @NotNull @Email @Size(max=254) String contactEmail,@NotNull @Size(max=40) String contactPhone,
        @NotNull @PositiveOrZero Long version) {}
    public record ProfileRequest(@NotBlank @Size(max=120) String displayName) {}
    private int page(int value) {
        if(value<0 || value>10000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Página inválida.");
        return value;
    }
    @GetMapping("/capabilities")
    public WorkspaceService.Capabilities capabilities(@AuthenticationPrincipal IdentityService.Account actor) {
        return service.capabilities(actor.id());
    }
    @GetMapping("/dashboard")
    public WorkspaceService.Dashboard dashboard(@AuthenticationPrincipal IdentityService.Account actor) {
        return service.dashboard(actor.id());
    }
    @GetMapping("/settings")
    public WorkspaceService.Settings settings(@AuthenticationPrincipal IdentityService.Account actor) {
        return service.settings(actor.id());
    }
    @PostMapping("/settings")
    public WorkspaceService.Settings saveSettings(@AuthenticationPrincipal IdentityService.Account actor,@Valid @RequestBody SettingsRequest request) {
        return service.saveSettings(actor.id(),request.displayName(),request.contactEmail(),request.contactPhone(),request.version());
    }
    @GetMapping("/audit")
    public WorkspaceService.Page<WorkspaceService.AuditItem> audit(@AuthenticationPrincipal IdentityService.Account actor,
        @RequestParam(defaultValue="AUTH") String category,@RequestParam(defaultValue="0") int page) {
        return service.audit(actor.id(),category,page(page));
    }
    @GetMapping("/notifications")
    public WorkspaceService.Notifications notifications(@AuthenticationPrincipal IdentityService.Account actor,
        @RequestParam(defaultValue="0") int page) {
        return service.notifications(actor.id(),page(page));
    }
    @PostMapping("/notifications/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@AuthenticationPrincipal IdentityService.Account actor,@PathVariable UUID id) {service.markRead(actor.id(),id);}
    @PostMapping("/profile")
    public IdentityService.Account profile(@AuthenticationPrincipal IdentityService.Account actor,@Valid @RequestBody ProfileRequest request) {
        return service.updateProfile(actor.id(),request.displayName());
    }
}
