package br.com.mozarts.ops;

import br.com.mozarts.identity.IdentityService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/ops")
public class OperationsController {
    private final OperationsService service;
    public OperationsController(OperationsService service){this.service=service;}
    public record CustomerFields(@NotBlank @Size(max=120) String displayName,@NotNull @Size(max=120) String company,
        @NotBlank @Size(max=12) String kind,@NotNull @Size(max=160) String legalName,@Size(max=24) String document,
        @NotNull @Size(max=40) String phone,@NotNull @Size(max=240) String address,@NotNull @Size(max=100) String city,
        @NotNull @Size(max=2) String state,@NotNull @Size(max=10) String postalCode){}
    public record NewCustomer(@NotBlank @Email @Size(max=254) String email,@NotNull @Valid CustomerFields fields){}
    public record EditCustomer(@NotNull @Valid CustomerFields fields,@NotNull @PositiveOrZero Long version){}
    public record ProjectFields(@NotBlank @Size(max=160) String title,@NotNull @Size(max=3000) String description,
        @NotNull UUID ownerId,@NotBlank @Size(max=10) String priority,@NotNull LocalDate startOn,@NotNull LocalDate dueOn){}
    public record NewProject(@NotNull UUID customerId,@NotNull @Valid ProjectFields fields){}
    public record EditProject(@NotNull @Valid ProjectFields fields,@NotBlank @Size(max=16) String status,@NotNull @PositiveOrZero Long version){}
    public record TaskFields(@NotBlank @Size(max=160) String title,@NotNull @Size(max=3000) String description,
        @NotNull UUID assigneeId,@NotBlank @Size(max=10) String priority,@NotNull LocalDate dueOn){}
    public record EditTask(@NotNull @Valid TaskFields fields,@NotNull @PositiveOrZero Long version){}
    public record TaskStatus(@NotBlank @Size(max=16) String status,@NotNull @PositiveOrZero Long version){}
    public record Submission(@NotBlank @Size(max=160) String title,@NotBlank @Size(max=1000) String artifactUrl){}
    public record Review(@NotBlank @Size(max=16) String status,@NotNull @Size(max=1000) String note){}
    public record Created(UUID id){}
    private int page(int value){if(value<0||value>10000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Página inválida.");return value;}
    @GetMapping("/customers") public OperationsService.Page<OperationsService.Customer> customers(@AuthenticationPrincipal IdentityService.Account a,@RequestParam(defaultValue="") @Size(max=120) String q,@RequestParam(defaultValue="0") int page){return service.customers(a.id(),q,page(page));}
    @PostMapping("/customers") @ResponseStatus(HttpStatus.CREATED) public Created createCustomer(@AuthenticationPrincipal IdentityService.Account a,@Valid @RequestBody NewCustomer r){return new Created(service.createCustomer(a.id(),r));}
    @PostMapping("/customers/{id}/update") @ResponseStatus(HttpStatus.NO_CONTENT) public void editCustomer(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody EditCustomer r){service.editCustomer(a.id(),id,r);}
    @GetMapping("/customers/{id}/history") public OperationsService.Page<OperationsService.Event> customerHistory(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@RequestParam(defaultValue="0") int page){return service.customerHistory(a.id(),id,page(page));}
    @GetMapping("/owners") public List<OperationsService.Owner> owners(@AuthenticationPrincipal IdentityService.Account a){return service.owners(a.id());}
    @GetMapping("/projects") public OperationsService.Page<OperationsService.Project> projects(@AuthenticationPrincipal IdentityService.Account a,@RequestParam(defaultValue="") String status,@RequestParam(defaultValue="0") int page){return service.projects(a.id(),status,page(page));}
    @GetMapping("/projects/{id}") public OperationsService.Project project(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id){return service.project(a.id(),id);}
    @PostMapping("/projects") @ResponseStatus(HttpStatus.CREATED) public Created createProject(@AuthenticationPrincipal IdentityService.Account a,@Valid @RequestBody NewProject r){return new Created(service.createProject(a.id(),r));}
    @PostMapping("/projects/{id}/update") @ResponseStatus(HttpStatus.NO_CONTENT) public void editProject(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody EditProject r){service.editProject(a.id(),id,r);}
    @GetMapping("/projects/{id}/tasks") public OperationsService.Page<OperationsService.Task> tasks(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@RequestParam(defaultValue="") String status,@RequestParam(defaultValue="0") int page){return service.tasks(a.id(),id,status,page(page));}
    @PostMapping("/projects/{id}/tasks") @ResponseStatus(HttpStatus.CREATED) public Created createTask(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody TaskFields r){return new Created(service.createTask(a.id(),id,r));}
    @PostMapping("/tasks/{id}/update") @ResponseStatus(HttpStatus.NO_CONTENT) public void editTask(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody EditTask r){service.editTask(a.id(),id,r);}
    @PostMapping("/tasks/{id}/status") @ResponseStatus(HttpStatus.NO_CONTENT) public void status(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody TaskStatus r){service.taskStatus(a.id(),id,r);}
    @GetMapping("/tasks/{id}/deliverables") public OperationsService.Page<OperationsService.Deliverable> deliverables(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@RequestParam(defaultValue="0") int page){return service.deliverables(a.id(),id,page(page));}
    @PostMapping("/tasks/{id}/deliverables") @ResponseStatus(HttpStatus.CREATED) public Created submit(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody Submission r){return new Created(service.submit(a.id(),id,r));}
    @PostMapping("/deliverables/{id}/review") @ResponseStatus(HttpStatus.NO_CONTENT) public void review(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@Valid @RequestBody Review r){service.review(a.id(),id,r);}
    @GetMapping("/projects/{id}/history") public OperationsService.Page<OperationsService.Event> history(@AuthenticationPrincipal IdentityService.Account a,@PathVariable UUID id,@RequestParam(defaultValue="0") int page){return service.history(a.id(),id,page(page));}
    @GetMapping("/metrics") public OperationsService.Metrics metrics(@AuthenticationPrincipal IdentityService.Account a){return service.metrics(a.id());}
}
