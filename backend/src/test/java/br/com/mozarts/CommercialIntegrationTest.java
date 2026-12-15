package br.com.mozarts;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import java.util.regex.Pattern;
import java.math.BigDecimal;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
 properties={"mozart.iam.secure-cookies=false","mozart.mail.enabled=false","mozart.proposal.acceptance-enabled=true"})
class CommercialIntegrationTest {
 @LocalServerPort int port;
 @Autowired JdbcTemplate db;
 private static final String PASSWORD="synthetic-commercial-password-2026";
 private HttpClient browser(){return HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).connectTimeout(Duration.ofSeconds(5)).build();}
 private HttpRequest.Builder request(String path){return HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/"+path)).timeout(Duration.ofSeconds(20));}
 private HttpResponse<String> get(HttpClient c,String path)throws Exception{return c.send(request(path).GET().build(),HttpResponse.BodyHandlers.ofString());}
 private String field(String body,String name){var m=Pattern.compile("\""+name+"\"\\s*:\\s*\"([^\"]+)\"").matcher(body);assertThat(m.find()).isTrue();return m.group(1);}
 private HttpResponse<String> post(HttpClient c,String path,String body)throws Exception{
  var csrf=get(c,"auth/csrf");assertThat(csrf.statusCode()).isEqualTo(200);
  return c.send(request(path).header("Content-Type","application/json").header("X-XSRF-TOKEN",field(csrf.body(),"token")).POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
 }
 private UUID user(String role){UUID id=UUID.randomUUID();
  db.update("insert into mozart.iam_account(id,email,display_name,password_hash,role) values (?,?,?,?,?)",id,id+"@example.invalid","Synthetic commercial account",new BCryptPasswordEncoder(12).encode(PASSWORD),role);return id;}
 private void login(HttpClient c,UUID id)throws Exception{assertThat(post(c,"auth/login","{\"email\":\""+id+"@example.invalid\",\"password\":\""+PASSWORD+"\"}").statusCode()).isEqualTo(200);}
 private String payload(UUID customer,String service,String discount,LocalDate valid){
  return """
   {"customerId":"%s","projectId":null,"leadId":null,"title":"Proposta de criação","terms":"Condições e escopo","validUntil":"%s","discount":%s,
    "items":[{"serviceId":"%s","quantity":3,"unitPrice":100.10}]}
   """.formatted(customer,valid,discount,service);
 }
 @Test void lifecycleMoneyPdfRevisionsAndAccess()throws Exception{
  var admin=browser();var staff=browser();var anon=browser();login(admin,user("ADMIN"));login(staff,user("STAFF"));
  UUID customer=UUID.randomUUID();
  db.update("insert into mozart.crm_customer(id,email,display_name,company) values (?,?,?,?)",customer,customer+"@example.invalid","Cliente sintético","Empresa");
  assertThat(get(anon,"commercial/proposals").statusCode()).isEqualTo(403);
  assertThat(get(staff,"commercial/proposals").statusCode()).isEqualTo(403);
  String catalog="{\"title\":\"Identidade visual\",\"description\":\"Serviço de teste\",\"price\":100.10}";
  assertThat(post(staff,"commercial/catalog",catalog).statusCode()).isEqualTo(403);
  var created=post(admin,"commercial/catalog",catalog);assertThat(created.statusCode()).isEqualTo(201);String service=field(created.body(),"id");
  LocalDate valid=LocalDate.now(ZoneId.of("America/Sao_Paulo")).plusDays(10);
  assertThat(post(admin,"commercial/proposals",payload(customer,service,"301.00",valid)).statusCode()).isEqualTo(400);
  assertThat(post(admin,"commercial/proposals",payload(customer,service,"0",valid.minusDays(20))).statusCode()).isEqualTo(400);
  String original=payload(customer,service,"0.30",valid);
  var p=post(admin,"commercial/proposals",original);assertThat(p.statusCode()).isEqualTo(201);
  String id=field(p.body(),"id"),path="commercial/proposals/"+id;
  assertThat(db.queryForObject("select total from mozart.com_proposal where id=?",BigDecimal.class,UUID.fromString(id))).isEqualByComparingTo("300.00");
  assertThat(get(staff,path+"/pdf").statusCode()).isEqualTo(403);
  var pdf=admin.send(request(path+"/pdf").GET().build(),HttpResponse.BodyHandlers.ofByteArray());assertThat(pdf.statusCode()).isEqualTo(200);
  try(var document=Loader.loadPDF(pdf.body())){assertThat(new PDFTextStripper().getText(document)).contains("MozArt","RASCUNHO","300,00","criação");}
  var next=post(admin,path+"/revision","{\"fields\":"+original+",\"version\":0}");assertThat(next.statusCode()).isEqualTo(201);
  assertThat(get(admin,path).body()).contains("SUPERSEDED");assertThat(post(admin,path+"/revision","{\"fields\":"+original+",\"version\":0}").statusCode()).isEqualTo(409);
  String id2=field(next.body(),"id"),path2="commercial/proposals/"+id2;
  assertThat(post(admin,path2+"/decision","{\"status\":\"ISSUED\",\"note\":\"\",\"version\":0}").statusCode()).isEqualTo(204);
  assertThat(post(admin,path2+"/send","{\"version\":1}").statusCode()).isEqualTo(503);
  assertThat(post(admin,path2+"/decision","{\"status\":\"ACCEPTED\",\"note\":\"\",\"version\":1}").statusCode()).isEqualTo(409);
  assertThat(post(admin,path2+"/decision","{\"status\":\"ACCEPTED\",\"note\":\"Synthetic external acceptance\",\"version\":1}").statusCode()).isEqualTo(204);
  String dates="{\"startOn\":\""+valid+"\",\"endOn\":\""+valid.plusDays(30)+"\"}";
  String draftPath=path2+"/contract-draft";
  assertThat(post(staff,draftPath,dates).statusCode()).isEqualTo(403);
  assertThat(post(anon,draftPath,dates).statusCode()).isEqualTo(403);
  assertThat(post(admin,path+"/contract-draft",dates).statusCode()).isEqualTo(409);
  assertThat(post(admin,draftPath,dates.replace(valid.plusDays(30).toString(),valid.minusDays(1).toString())).statusCode()).isEqualTo(400);
  var draft=post(admin,draftPath,dates);assertThat(draft.statusCode()).isEqualTo(200);
  assertThat(draft.body()).contains("Cliente sintético",customer+"@example.invalid","R$ 300,00","Identidade visual","Condições e escopo","maxClausesLength");
  assertThat(db.queryForObject("select count(*) from mozart.com_contract where proposal_id=?",Long.class,UUID.fromString(id2))).isZero();
  String contract="""
   {"proposalId":"%s","title":"Contrato de teste","clauses":"Cláusula revisada pelo operador","startOn":"%s","endOn":"%s"}
   """.formatted(id2,valid,valid.plusDays(30));
  assertThat(post(staff,"commercial/contracts/generated",contract).statusCode()).isEqualTo(403);
  assertThat(post(admin,"commercial/contracts/generated",contract.replace("Cláusula revisada pelo operador","a".repeat(5000))).statusCode()).isEqualTo(400);
  var c=post(admin,"commercial/contracts/generated",contract);assertThat(c.statusCode()).isEqualTo(201);
  assertThat(post(admin,"commercial/contracts/generated",contract).statusCode()).isEqualTo(409);
  assertThat(post(admin,draftPath,dates).statusCode()).isEqualTo(409);
  String cid=field(c.body(),"id");
  assertThat(db.queryForObject("select amount from mozart.com_contract where id=?",BigDecimal.class,UUID.fromString(cid))).isEqualByComparingTo("300.00");
  assertThat(db.queryForObject("select terms from mozart.com_contract where id=?",String.class,UUID.fromString(cid))).contains("Cliente sintético",customer+"@example.invalid","R$ 300,00","Cláusula revisada pelo operador",id2);
  assertThat(post(admin,"commercial/contracts/"+cid+"/state","{\"status\":\"ACTIVE\",\"evidence\":\"External signed document reference\",\"version\":0}").statusCode()).isEqualTo(204);
  assertThat(get(admin,path2+"/history").body()).contains("CONTRACT_ACTIVE","ACCEPTED");
 }

 @Test void publicAcceptanceIsExplicitSingleUseAndNotifiesAdmins()throws Exception{
  var admin=browser();var staff=browser();var client=browser();UUID adminId=user("ADMIN");login(admin,adminId);login(staff,user("STAFF"));
  UUID customer=UUID.randomUUID();
  db.update("insert into mozart.crm_customer(id,email,display_name,company) values (?,?,?,?)",customer,customer+"@example.invalid","Cliente sintético","Empresa");
  String service=field(post(admin,"commercial/catalog","{\"title\":\"Design\",\"description\":\"Teste\",\"price\":100}").body(),"id");
  LocalDate valid=LocalDate.now(ZoneId.of("America/Sao_Paulo")).plusDays(10);
  String original=payload(customer,service,"0.30",valid);
  String id=field(post(admin,"commercial/proposals",original).body(),"id"),path="commercial/proposals/"+id;
  assertThat(post(admin,path+"/share","{\"version\":0}").statusCode()).isEqualTo(409);
  assertThat(post(admin,path+"/decision","{\"status\":\"ISSUED\",\"note\":\"\",\"version\":0}").statusCode()).isEqualTo(204);
  assertThat(post(staff,path+"/share","{\"version\":1}").statusCode()).isEqualTo(403);
  var old=post(admin,path+"/share","{\"version\":1}");assertThat(old.statusCode()).isEqualTo(200);
  String oldToken=field(old.body(),"url").split("#",2)[1];
  String oldView="{\"token\":\""+oldToken+"\"}";
  assertThat(post(client,"public/proposal/view",oldView).statusCode()).isEqualTo(200);
  assertThat(db.queryForObject("select status from mozart.com_proposal where id=?",String.class,UUID.fromString(id))).isEqualTo("ISSUED");
  var next=post(admin,path+"/revision","{\"fields\":"+original+",\"version\":1}");assertThat(next.statusCode()).isEqualTo(201);
  assertThat(post(client,"public/proposal/view",oldView).statusCode()).isEqualTo(404);
  String id2=field(next.body(),"id"),p2="commercial/proposals/"+id2;
  assertThat(post(admin,p2+"/decision","{\"status\":\"ISSUED\",\"note\":\"\",\"version\":0}").statusCode()).isEqualTo(204);
  var share=post(admin,p2+"/share","{\"version\":1}");assertThat(share.statusCode()).isEqualTo(200);
  String url=field(share.body(),"url"),token=url.split("#",2)[1],view="{\"token\":\""+token+"\"}";
  byte[] pdf=java.util.Base64.getDecoder().decode(field(share.body(),"pdfBase64"));
  try(var document=Loader.loadPDF(pdf)){
   assertThat(new PDFTextStripper().getText(document)).contains("REVISAR E ACEITAR PROPOSTA");
   boolean found=false;
   for(var page:document.getPages())for(var annotation:page.getAnnotations())
    if(annotation instanceof org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink link
     &&link.getAction() instanceof org.apache.pdfbox.pdmodel.interactive.action.PDActionURI action
     &&url.equals(action.getURI()))found=true;
   assertThat(found).isTrue();
  }
  var details=post(client,"public/proposal/view",view);assertThat(details.statusCode()).isEqualTo(200);
  assertThat(details.body()).contains("total","items").doesNotContain(customer.toString(),customer+"@example.invalid",token);
  String accept="{\"token\":\""+token+"\",\"name\":\"Cliente teste\",\"consent\":true}";
  var noCsrf=client.send(request("public/proposal/accept").header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(accept)).build(),HttpResponse.BodyHandlers.ofString());
  assertThat(noCsrf.statusCode()).isEqualTo(403);
  assertThat(post(client,"public/proposal/accept",accept.replace("true","false")).statusCode()).isEqualTo(400);
  assertThat(post(client,"public/proposal/accept",accept).statusCode()).isEqualTo(204);
  assertThat(post(client,"public/proposal/accept",accept).statusCode()).isEqualTo(404);
  assertThat(post(client,"public/proposal/view",view).statusCode()).isEqualTo(404);
  assertThat(get(admin,p2).body()).contains("ACCEPTED");
  assertThat(get(admin,p2+"/history").body()).contains("CUSTOMER_ACCEPTED","Cliente teste");
  assertThat(get(admin,"workspace/notifications").body()).contains("PROPOSAL_ACCEPTED");
  assertThat(get(staff,"workspace/notifications").body()).doesNotContain("PROPOSAL_ACCEPTED");
  assertThat(db.queryForObject("select count(*) from mozart.com_acceptance where proposal_id=?",Long.class,UUID.fromString(id2))).isEqualTo(1L);
  assertThat(db.queryForObject("select notice_status from mozart.com_acceptance where proposal_id=?",String.class,UUID.fromString(id2))).isEqualTo("PENDING");
  assertThat(db.queryForObject("select count(*) from mozart.iam_auth_event where account_id=? and event_type='PROPOSAL_ACCEPTED'",Long.class,adminId)).isEqualTo(1L);
  assertThat(db.queryForObject("select token_hash from mozart.com_share where proposal_id=?",String.class,UUID.fromString(id2))).hasSize(64).isNotEqualTo(token);
 }
}
