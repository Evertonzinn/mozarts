package br.com.mozarts.commercial;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/public/proposal")
public class PublicProposalController {
 private final ProposalAcceptance service;
 public PublicProposalController(ProposalAcceptance service){this.service=service;}
 public record View(@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{43}") String token){}
 public record Accept(@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{43}") String token,
  @NotBlank @Size(max=120) String name,@NotNull @AssertTrue Boolean consent){}
 @PostMapping("/view") public ResponseEntity<ProposalAcceptance.PublicProposal> view(@Valid @RequestBody View r){
  return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.view(r.token()));
 }
 @PostMapping("/accept") public ResponseEntity<Void> accept(@Valid @RequestBody Accept r){
  service.accept(r.token(),r.name());return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
 }
}
