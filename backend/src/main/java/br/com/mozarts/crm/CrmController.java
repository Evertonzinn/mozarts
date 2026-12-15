package br.com.mozarts.crm;

import br.com.mozarts.identity.IdentityService;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@ConditionalOnWebApplication(type=ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1")
public class CrmController {
    private final CrmService crm;
    private final LeadMailNotifier mail;
    private final boolean publicEnabled;
    public CrmController(CrmService crm,LeadMailNotifier mail,@Value("${mozart.crm.public-enabled:false}") boolean enabled){
        this.crm=crm;this.mail=mail;this.publicEnabled=enabled;
    }
    public record PublicStatus(boolean enabled){}
    public record Accepted(boolean accepted){}
    public record Briefing(@NotNull UUID requestId,@NotBlank @Size(max=120) String displayName,
        @NotBlank @Email @Size(max=254) String email,@NotNull @Size(max=120) String company,
        @NotBlank @Size(max=80) String service,@NotBlank @Size(max=3000) String briefing,
        @NotNull @AssertTrue Boolean consent,@NotNull @Size(max=200) String honeypot){}
    public record Manual(@NotBlank @Size(max=120) String displayName,@NotBlank @Email @Size(max=254) String email,
        @NotNull @Size(max=120) String company,@NotBlank @Size(max=80) String service,@NotBlank @Size(max=3000) String briefing){}
    public record Update(@NotBlank @Size(max=16) String stage,UUID ownerId,OffsetDateTime followUpAt,@NotNull @PositiveOrZero Long version){}
    public record Note(@NotBlank @Size(max=2000) String text){}
    public record Conversion(@NotNull @PositiveOrZero Long version){}
    public record Created(UUID id){}
    private int page(int p){if(p<0||p>10000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Página inválida.");return p;}
    @GetMapping("/public/briefing/status") public PublicStatus status(){return new PublicStatus(publicEnabled);}
    @PostMapping("/public/briefing") @ResponseStatus(HttpStatus.ACCEPTED)
    public Accepted capture(@Valid @RequestBody Briefing in){
        if(!publicEnabled)throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Envio indisponível.");
        if(!in.honeypot().isBlank())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Solicitação inválida.");
        if(!crm.allowPublic(in.email()))throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Tente novamente mais tarde.");
        if(crm.capture(in.requestId(),in.displayName(),in.email(),in.company(),in.service(),in.briefing()))mail.newBriefing();
        return new Accepted(true);
    }
    @GetMapping("/crm/leads")
    public CrmService.Page<CrmService.Lead> leads(@AuthenticationPrincipal IdentityService.Account a,@RequestParam String stage,@RequestParam(defaultValue="0") int page){
        return crm.list(a.id(),stage,page(page));}
    @GetMapping("/crm/metrics")
    public CrmService.Metrics metrics(@AuthenticationPrincipal IdentityService.Account a){return crm.metrics(a.id());}
    @GetMapping("/crm/owners")
    public List<CrmService.Owner> owners(@AuthenticationPrincipal IdentityService.Account a){return crm.owners(a.id());}
    @PostMapping("/crm/leads") @ResponseStatus(HttpStatus.CREATED)
    public Created create(@AuthenticationPrincipal IdentityService.Account a,@Valid @RequestBody Manual in){
        return new Created(crm.create(a.id(),in.displayName(),in.email(),in.company(),in.service(),in.briefing()));}
    @PostMapping("/crm/leads/{id}/update") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody Update in){
        crm.update(a.id(),id,in.stage(),in.ownerId(),in.followUpAt(),in.version());}
    @PostMapping("/crm/leads/{id}/note") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void note(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody Note in){crm.note(a.id(),id,in.text());}
    @GetMapping("/crm/leads/{id}/history")
    public CrmService.Page<CrmService.Event> history(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@RequestParam(defaultValue="0") int page){
        return crm.history(a.id(),id,page(page));}
    @PostMapping("/crm/leads/{id}/convert")
    public Created convert(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody Conversion in){
        return new Created(crm.convert(a.id(),id,in.version()));}
}
