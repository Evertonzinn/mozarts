package br.com.mozarts.commercial;

import br.com.mozarts.identity.IdentityService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/commercial")
public class CommercialController {
    private final CommercialService service;
    private final ProposalDelivery delivery;
    private final ProposalAcceptance acceptance;
    public CommercialController(CommercialService service,ProposalDelivery delivery,ProposalAcceptance acceptance){this.service=service;this.delivery=delivery;this.acceptance=acceptance;}
    public record CatalogFields(@NotBlank @Size(max=160) String title,@NotNull @Size(max=1000) String description,
        @NotNull @DecimalMin("0.00") @Digits(integer=10,fraction=2) BigDecimal price){}
    public record CatalogEdit(@NotNull @Valid CatalogFields fields,@NotNull Boolean active,@NotNull @PositiveOrZero Long version){}
    public record Item(@NotNull UUID serviceId,@Min(1) @Max(1000) int quantity,
        @NotNull @DecimalMin("0.00") @Digits(integer=10,fraction=2) BigDecimal unitPrice){}
    public record ProposalFields(@NotNull UUID customerId,UUID projectId,UUID leadId,@NotBlank @Size(max=160) String title,
        @NotNull @Size(max=3000) String terms,@NotNull LocalDate validUntil,
        @NotNull @DecimalMin("0.00") @Digits(integer=12,fraction=2) BigDecimal discount,
        @NotEmpty @Size(max=30) List<@NotNull @Valid Item> items){}
    public record Revision(@NotNull @Valid ProposalFields fields,@NotNull @PositiveOrZero Long version){}
    public record Decision(@NotBlank @Size(max=16) String status,@NotNull @Size(max=1000) String note,@NotNull @PositiveOrZero Long version){}
    public record Send(@NotNull @PositiveOrZero Long version){}
    public record ContractFields(@NotNull UUID proposalId,@NotBlank @Size(max=160) String title,@NotBlank @Size(max=5000) String terms,
        @NotNull LocalDate startOn,@NotNull LocalDate endOn){}
    public record DraftDates(@NotNull LocalDate startOn,@NotNull LocalDate endOn){}
    public record GeneratedContractFields(@NotNull UUID proposalId,@NotBlank @Size(max=160) String title,
        @NotBlank @Size(max=5000) String clauses,@NotNull LocalDate startOn,@NotNull LocalDate endOn){}
    public record ContractState(@NotBlank @Size(max=16) String status,@NotBlank @Size(max=1000) String evidence,@NotNull @PositiveOrZero Long version){}
    public record Created(UUID id){}
    private int page(int p){if(p<0||p>10000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Página inválida.");return p;}
    @GetMapping("/catalog") public CommercialService.Page<CommercialService.Catalog> catalog(@AuthenticationPrincipal IdentityService.Account a,@RequestParam(defaultValue="0") int page){return service.catalog(a.id(),page(page));}
    @PostMapping("/catalog") @ResponseStatus(HttpStatus.CREATED) public Created createCatalog(@AuthenticationPrincipal IdentityService.Account a,@Valid @RequestBody CatalogFields r){return new Created(service.createCatalog(a.id(),r));}
    @PostMapping("/catalog/{id}/update") @ResponseStatus(HttpStatus.NO_CONTENT) public void editCatalog(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody CatalogEdit r){service.editCatalog(a.id(),id,r);}
    @GetMapping("/proposals") public CommercialService.Page<CommercialService.Proposal> proposals(@AuthenticationPrincipal IdentityService.Account a,@RequestParam(defaultValue="0") int page){return service.proposals(a.id(),page(page));}
    @GetMapping("/proposals/{id}") public CommercialService.Detail proposal(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id){return service.detail(a.id(),id);}
    @PostMapping("/proposals") @ResponseStatus(HttpStatus.CREATED) public Created create(@AuthenticationPrincipal IdentityService.Account a,@Valid @RequestBody ProposalFields r){return new Created(service.create(a.id(),r));}
    @PostMapping("/proposals/{id}/revision") @ResponseStatus(HttpStatus.CREATED) public Created revision(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody Revision r){return new Created(service.revise(a.id(),id,r));}
    @PostMapping("/proposals/{id}/decision") @ResponseStatus(HttpStatus.NO_CONTENT) public void decision(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody Decision r){service.decision(a.id(),id,r);}
    @GetMapping("/proposals/{id}/pdf") public ResponseEntity<byte[]> pdf(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id){
        byte[] bytes=ProposalPdf.render(service.detail(a.id(),id));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
            .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\"mozart-proposta-"+id+".pdf\"").body(bytes);
    }
    @PostMapping("/proposals/{id}/share") public ResponseEntity<ProposalAcceptance.Share> share(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody Send r){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(acceptance.issue(a.id(),id,r.version()));}
    @PostMapping("/proposals/{id}/send") public ProposalDelivery.Result send(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody Send r){return delivery.send(a.id(),id,r.version());}
    @GetMapping("/proposals/{id}/history") public CommercialService.Page<CommercialService.Event> history(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@RequestParam(defaultValue="0") int page){return service.history(a.id(),id,page(page));}
    @GetMapping("/contracts") public CommercialService.Page<CommercialService.Contract> contracts(@AuthenticationPrincipal IdentityService.Account a,@RequestParam(defaultValue="0") int page){return service.contracts(a.id(),page(page));}
    @PostMapping("/proposals/{id}/contract-draft")
    public ResponseEntity<ContractDraftGenerator.Draft> contractDraft(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody DraftDates r){
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.contractDraft(a.id(),id,r));
    }
    @PostMapping("/contracts/generated") @ResponseStatus(HttpStatus.CREATED)
    public Created generatedContract(@AuthenticationPrincipal IdentityService.Account a,@Valid @RequestBody GeneratedContractFields r){
        return new Created(service.generatedContract(a.id(),r));
    }
    @PostMapping("/contracts") @ResponseStatus(HttpStatus.CREATED) public Created contract(@AuthenticationPrincipal IdentityService.Account a,@Valid @RequestBody ContractFields r){return new Created(service.contract(a.id(),r));}
    @PostMapping("/contracts/{id}/state") @ResponseStatus(HttpStatus.NO_CONTENT) public void contractState(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody ContractState r){service.contractState(a.id(),id,r);}
}
