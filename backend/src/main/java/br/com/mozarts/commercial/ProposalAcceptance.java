package br.com.mozarts.commercial;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProposalAcceptance {
 private final JdbcTemplate db;
 private final CommercialService commercial;
 private final boolean enabled;
 private final String url;
 private final SecureRandom random=new SecureRandom();
 public ProposalAcceptance(JdbcTemplate db,CommercialService commercial,
   @Value("${mozart.proposal.acceptance-enabled:false}") boolean enabled,
   @Value("${mozart.proposal.acceptance-url}") String url){
  this.db=db;this.commercial=commercial;this.enabled=enabled;this.url=url;
  if(enabled&&!List.of("https://mozarts.com.br/proposta/","https://www.mozarts.com.br/proposta/","http://127.0.0.1:5173/proposta/").contains(url))
    throw new IllegalArgumentException("Invalid proposal acceptance URL");
 }
 public record Share(String url,String pdfBase64){}
 public record PublicItem(String title,int quantity,BigDecimal unitPrice){}
 public record PublicProposal(String title,int revision,String terms,LocalDate validUntil,BigDecimal subtotal,BigDecimal discount,BigDecimal total,List<PublicItem> items){}
 private record Match(UUID shareId,UUID proposalId,String status,LocalDate validUntil){}
 public boolean enabled(){return enabled;}
 private static ResponseStatusException unavailable(){return new ResponseStatusException(HttpStatus.NOT_FOUND,"Esta proposta não está disponível para aceite.");}
 private static LocalDate today(){return LocalDate.now(ZoneId.of("America/Sao_Paulo"));}
 private void lock(){db.query("select pg_advisory_xact_lock(62020001)",(r,n)->1);}
 private static String hash(String token){
  try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII)));}
  catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
 }
 @Transactional
 public Share issue(UUID actor,UUID proposal,long version){
  if(!enabled)throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Aceite online indisponível.");
  lock();
  if(db.query("select id from mozart.iam_account where id=? and active and role='ADMIN' for update",(r,n)->r.getObject(1,UUID.class),actor).isEmpty())
   throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Acesso negado.");
  var detail=commercial.detail(actor,proposal);var p=detail.proposal();
  if(!p.status().equals("ISSUED")||p.validUntil().isBefore(today())||p.version()!=version)
    throw new ResponseStatusException(HttpStatus.CONFLICT,"Emita uma proposta válida e atualize a página.");
  if(db.queryForObject("select count(*) from mozart.com_share where proposal_id=?",Long.class,proposal)>=20)
    throw new ResponseStatusException(HttpStatus.CONFLICT,"Limite de links desta revisão atingido.");
  byte[] bytes=new byte[32];random.nextBytes(bytes);String token=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  String link=url+"#"+token;
  byte[] pdf=ProposalPdf.render(detail,link);
  db.update("insert into mozart.com_share(id,proposal_id,token_hash,created_by) values (?,?,?,?)",UUID.randomUUID(),proposal,hash(token),actor);
  db.update("insert into mozart.com_event(id,proposal_id,actor_id,action,detail) values (?,?,?,'LINK_CREATED','Link de aceite criado')",UUID.randomUUID(),proposal,actor);
  return new Share(link,Base64.getEncoder().encodeToString(pdf));
 }
 private Match match(String token){
  if(!enabled||token==null||!token.matches("[A-Za-z0-9_-]{43}"))throw unavailable();
  var rows=db.query("""
   select s.id,p.id as proposal_id,p.status,p.valid_until from mozart.com_share s
   join mozart.com_proposal p on p.id=s.proposal_id where s.token_hash=?
   """,(r,n)->new Match(r.getObject("id",UUID.class),r.getObject("proposal_id",UUID.class),r.getString("status"),r.getObject("valid_until",LocalDate.class)),hash(token));
  if(rows.isEmpty())throw unavailable();return rows.getFirst();
 }
 private void valid(Match m){if(!m.status().equals("ISSUED")||m.validUntil().isBefore(today()))throw unavailable();}
 @Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
 public PublicProposal view(String token){
  Match m=match(token);valid(m);
  var items=db.query("select title,quantity,unit_price from mozart.com_proposal_item where proposal_id=? order by position",
   (r,n)->new PublicItem(r.getString(1),r.getInt(2),r.getBigDecimal(3)),m.proposalId());
  return db.queryForObject("select title,revision,terms,valid_until,subtotal,discount,total from mozart.com_proposal where id=?",
   (r,n)->new PublicProposal(r.getString(1),r.getInt(2),r.getString(3),r.getObject(4,LocalDate.class),r.getBigDecimal(5),r.getBigDecimal(6),r.getBigDecimal(7),items),m.proposalId());
 }
 @Transactional
 public void accept(String token,String name){
  if(name==null||name.isBlank()||name.length()>120)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Informe seu nome.");
  // Same lock as issue, administrative decisions, revision and contract creation.
  lock();Match m=match(token);valid(m);
  if(db.update("update mozart.com_proposal set status='ACCEPTED',decision_note='Aceite online registrado',version=version+1 where id=? and status='ISSUED'",m.proposalId())!=1)throw unavailable();
  db.update("insert into mozart.com_acceptance(proposal_id,share_id,signer_name,consent_version) values (?,?,?,'proposal-accept-v1')",m.proposalId(),m.shareId(),name.strip());
  db.update("insert into mozart.com_event(id,proposal_id,actor_id,action,detail) values (?,?,null,'CUSTOMER_ACCEPTED',?)",UUID.randomUUID(),m.proposalId(),"Aceite online informado por: "+name.strip());
  db.update("""
   insert into mozart.iam_auth_event(id,account_id,event_type)
   select gen_random_uuid(),id,'PROPOSAL_ACCEPTED' from mozart.iam_account where active and role='ADMIN'
   """);
 }
}
