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
 properties={"mozart.iam.secure-cookies=false","mozart.mail.enabled=false"})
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
  String contract="""
   {"proposalId":"%s","title":"Contrato de teste","terms":"Escopo de teste","startOn":"%s","endOn":"%s"}
   """.formatted(id2,valid,valid.plusDays(30));
  var c=post(admin,"commercial/contracts",contract);assertThat(c.statusCode()).isEqualTo(201);
  assertThat(post(admin,"commercial/contracts",contract).statusCode()).isEqualTo(409);
  String cid=field(c.body(),"id");
  assertThat(db.queryForObject("select amount from mozart.com_contract where id=?",BigDecimal.class,UUID.fromString(cid))).isEqualByComparingTo("300.00");
  assertThat(post(admin,"commercial/contracts/"+cid+"/state","{\"status\":\"ACTIVE\",\"evidence\":\"External signed document reference\",\"version\":0}").statusCode()).isEqualTo(204);
  assertThat(get(admin,path2+"/history").body()).contains("CONTRACT_ACTIVE","ACCEPTED");
 }
}
