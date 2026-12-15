package br.com.mozarts.finance;

import br.com.mozarts.identity.IdentityService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/finance")
public class FinanceController {
 private final FinanceService service;
 public FinanceController(FinanceService service){this.service=service;}
 public record CategoryFields(@NotBlank @Size(max=3) String direction,@NotBlank @Size(max=100) String title){}
 public record EntryFields(@NotNull UUID requestId,@NotBlank @Size(max=3) String direction,@NotNull UUID categoryId,
  @NotBlank @Size(max=180) String title,@NotNull @DecimalMin("0.01") @Digits(integer=12,fraction=2) BigDecimal amount,
  @NotNull LocalDate dueOn,UUID customerId,UUID projectId){}
 public record Schedule(@Min(1) @Max(60) int installments,@NotNull LocalDate firstDue){}
 public record Settle(@NotNull @PositiveOrZero Long version,@NotNull LocalDate occurredOn,@NotBlank @Size(max=16) String method,@NotBlank @Size(max=180) String reference){}
 public record Reverse(@NotNull @PositiveOrZero Long version,@NotNull LocalDate occurredOn,@NotBlank @Size(max=180) String reason){}
 public record Cancel(@NotNull @PositiveOrZero Long version,@NotBlank @Size(max=180) String reason){}
 public record Created(UUID id){}
 private int page(int p){if(p<0||p>10000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Página inválida.");return p;}
 @GetMapping("/summary") public FinanceService.Summary summary(@AuthenticationPrincipal IdentityService.Account a,@RequestParam LocalDate from,@RequestParam LocalDate to){return service.summary(a.id(),from,to);}
 @GetMapping("/cash-flow") public List<FinanceService.Day> cash(@AuthenticationPrincipal IdentityService.Account a,@RequestParam LocalDate from,@RequestParam LocalDate to){return service.cash(a.id(),from,to);}
 @GetMapping("/results") public FinanceService.Page<FinanceService.ResultLine> results(@AuthenticationPrincipal IdentityService.Account a,@RequestParam String group,@RequestParam LocalDate from,@RequestParam LocalDate to,@RequestParam(defaultValue="0") int page){return service.results(a.id(),group,from,to,page(page));}
 @GetMapping("/categories") public List<FinanceService.Category> categories(@AuthenticationPrincipal IdentityService.Account a){return service.categories(a.id());}
 @PostMapping("/categories") @ResponseStatus(HttpStatus.CREATED) public Created category(@AuthenticationPrincipal IdentityService.Account a,@Valid @RequestBody CategoryFields r){return new Created(service.category(a.id(),r));}
 @GetMapping("/contracts") public FinanceService.Page<FinanceService.Contract> contracts(@AuthenticationPrincipal IdentityService.Account a,@RequestParam(defaultValue="0") int page){return service.contracts(a.id(),page(page));}
 @PostMapping("/contracts/{id}/schedule") @ResponseStatus(HttpStatus.NO_CONTENT) public void schedule(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody Schedule r){service.schedule(a.id(),id,r);}
 @GetMapping("/entries") public FinanceService.Page<FinanceService.Entry> entries(@AuthenticationPrincipal IdentityService.Account a,@RequestParam(defaultValue="") String direction,@RequestParam(defaultValue="") String state,@RequestParam(defaultValue="0") int page){return service.entries(a.id(),direction,state,page(page));}
 @PostMapping("/entries") @ResponseStatus(HttpStatus.CREATED) public Created create(@AuthenticationPrincipal IdentityService.Account a,@Valid @RequestBody EntryFields r){return new Created(service.create(a.id(),r));}
 @PostMapping("/entries/{id}/settle") @ResponseStatus(HttpStatus.NO_CONTENT) public void settle(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody Settle r){service.settle(a.id(),id,r);}
 @PostMapping("/entries/{id}/reverse") @ResponseStatus(HttpStatus.NO_CONTENT) public void reverse(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody Reverse r){service.reverse(a.id(),id,r);}
 @PostMapping("/entries/{id}/cancel") @ResponseStatus(HttpStatus.NO_CONTENT) public void cancel(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody Cancel r){service.cancel(a.id(),id,r);}
 @GetMapping("/entries/{id}/history") public FinanceService.Page<FinanceService.Event> history(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@RequestParam(defaultValue="0") int page){return service.history(a.id(),id,page(page));}
}
