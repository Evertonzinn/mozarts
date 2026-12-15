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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
 properties={"mozart.iam.secure-cookies=false","mozart.mail.enabled=false"})
class FinanceIntegrationTest {
 @LocalServerPort int port;
 @Autowired JdbcTemplate db;
 private static final String PASSWORD="synthetic-finance-password-2026";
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

 @Test void financialLifecycleAndContractSchedule()throws Exception{
  var admin=browser();var staff=browser();var anon=browser();UUID actor=user("ADMIN");login(admin,actor);login(staff,user("STAFF"));
  LocalDate today=LocalDate.now(ZoneId.of("America/Sao_Paulo"));
  assertThat(get(anon,"finance/categories").statusCode()).isEqualTo(403);
  assertThat(get(staff,"finance/categories").statusCode()).isEqualTo(403);
  UUID requestId=UUID.randomUUID();
  String body="""
   {"requestId":"%s","direction":"IN","categoryId":"00000000-0000-0000-0000-000000002102","title":"Receita sintética","amount":100.01,"dueOn":"%s","customerId":null,"projectId":null}
   """.formatted(requestId,today.minusDays(1));
  assertThat(post(staff,"finance/entries",body).statusCode()).isEqualTo(403);
  var created=post(admin,"finance/entries",body);assertThat(created.statusCode()).isEqualTo(201);
  String id=field(created.body(),"id"),path="finance/entries/"+id;
  assertThat(field(post(admin,"finance/entries",body).body(),"id")).isEqualTo(id);
  assertThat(post(admin,"finance/entries",body.replace("100.01","100.02")).statusCode()).isEqualTo(409);
  assertThat(get(admin,"finance/entries?state=OVERDUE").body()).contains(id);
  String settlement="""
   {"version":0,"occurredOn":"%s","method":"PIX","reference":"Comprovante sintético"}
   """.formatted(today);
  assertThat(post(admin,path+"/settle",settlement).statusCode()).isEqualTo(204);
  assertThat(post(admin,path+"/settle",settlement).statusCode()).isEqualTo(409);
  assertThat(db.queryForObject("select count(*) from mozart.fin_movement where entry_id=?",Long.class,UUID.fromString(id))).isEqualTo(1L);
  assertThat(post(admin,path+"/cancel","{\"version\":1,\"reason\":\"Teste\"}").statusCode()).isEqualTo(409);
  String reverse="{\"version\":1,\"occurredOn\":\""+today+"\",\"reason\":\"Estorno de teste\"}";
  assertThat(post(admin,path+"/reverse",reverse).statusCode()).isEqualTo(204);
  assertThat(post(admin,path+"/reverse",reverse).statusCode()).isEqualTo(409);
  assertThat(post(admin,path+"/cancel","{\"version\":2,\"reason\":\"Teste\"}").statusCode()).isEqualTo(204);
  assertThat(get(admin,path+"/history").body()).contains("REVERSED","SETTLED","CANCELLED");
  assertThat(db.queryForObject("select sum(case when kind='SETTLE' then amount else -amount end) from mozart.fin_movement where entry_id=?",BigDecimal.class,UUID.fromString(id))).isEqualByComparingTo("0.00");
  UUID customer=UUID.randomUUID();
  db.update("insert into mozart.crm_customer(id,email,display_name,company) values (?,?,?,?)",customer,customer+"@example.invalid","Synthetic customer","Synthetic company");
  UUID proposal=UUID.randomUUID(),contract=UUID.randomUUID();
  db.update("""
   insert into mozart.com_proposal(id,family_id,revision,customer_id,customer_name,customer_email,title,terms,valid_until,subtotal,discount,status,created_by)
   values (?,?,1,?,?,?,?,?,?,100.01,0,'ACCEPTED',?)
   """,proposal,UUID.randomUUID(),customer,"Synthetic customer",customer+"@example.invalid","Synthetic proposal","Synthetic terms",today.plusDays(1),actor);
  db.update("""
   insert into mozart.com_contract(id,proposal_id,customer_id,title,terms,amount,start_on,end_on,status)
   values (?,?,?,'Synthetic contract','Terms',100.01,?,?,'ACTIVE')
   """,contract,proposal,customer,today,today.plusMonths(3));
  String schedule="{\"installments\":3,\"firstDue\":\""+today+"\"}";
  String endpoint="finance/contracts/"+contract+"/schedule";
  assertThat(post(admin,endpoint,schedule).statusCode()).isEqualTo(204);
  assertThat(post(admin,endpoint,schedule).statusCode()).isEqualTo(204);
  assertThat(post(admin,endpoint,schedule.replace(":3",":4")).statusCode()).isEqualTo(409);
  assertThat(db.queryForObject("select count(*) from mozart.fin_entry where contract_id=?",Long.class,contract)).isEqualTo(3L);
  assertThat(db.queryForObject("select sum(amount) from mozart.fin_entry where contract_id=?",BigDecimal.class,contract)).isEqualByComparingTo("100.01");
  assertThat(db.queryForObject("select amount from mozart.fin_entry where contract_id=? and installment=1",BigDecimal.class,contract)).isEqualByComparingTo("33.34");
  assertThat(post(admin,"commercial/contracts/"+contract+"/state","{\"status\":\"CANCELLED\",\"evidence\":\"Teste\",\"version\":0}").statusCode()).isEqualTo(409);
  String period="?from="+today+"&to="+today;
  assertThat(get(admin,"finance/summary"+period).statusCode()).isEqualTo(200);
  assertThat(get(admin,"finance/cash-flow"+period).statusCode()).isEqualTo(200);
  assertThat(get(admin,"finance/results"+period+"&group=project").statusCode()).isEqualTo(200);
  assertThat(get(staff,"finance/summary"+period).statusCode()).isEqualTo(403);
 }
}
