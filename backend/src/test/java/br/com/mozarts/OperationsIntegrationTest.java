package br.com.mozarts;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties={"mozart.iam.secure-cookies=false","mozart.mail.enabled=false","mozart.crm.public-enabled=false"})
class OperationsIntegrationTest {
    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    private static final String PASSWORD="synthetic-ops-password-2026";
    private HttpClient browser(){return HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).connectTimeout(Duration.ofSeconds(5)).build();}
    private HttpResponse<String> request(HttpClient c,String method,String path,String body,String csrf)throws Exception{
        var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/"+path)).timeout(Duration.ofSeconds(20));
        if(body!=null)b.header("Content-Type","application/json");
        if(csrf!=null)b.header("X-XSRF-TOKEN",csrf);
        return c.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    private String field(String body,String name){var m=Pattern.compile("\""+name+"\"\\s*:\\s*\"([^\"]+)\"").matcher(body);assertThat(m.find()).isTrue();return m.group(1);}
    private HttpResponse<String> get(HttpClient c,String path)throws Exception{return request(c,"GET",path,null,null);}
    private HttpResponse<String> post(HttpClient c,String path,String body)throws Exception{
        var csrf=get(c,"auth/csrf");assertThat(csrf.statusCode()).isEqualTo(200);
        return request(c,"POST",path,body,field(csrf.body(),"token"));
    }
    private UUID user(String role){
        UUID id=UUID.randomUUID();db.update("insert into mozart.iam_account(id,email,display_name,password_hash,role) values (?,?,?,?,?)",
            id,id+"@example.invalid","Synthetic operations account",new BCryptPasswordEncoder(12).encode(PASSWORD),role);return id;
    }
    private void login(HttpClient c,UUID id)throws Exception{assertThat(post(c,"auth/login","{\"email\":\""+id+"@example.invalid\",\"password\":\""+PASSWORD+"\"}").statusCode()).isEqualTo(200);}
    private String customerFields(){return """
        {"displayName":"Synthetic customer","company":"Synthetic company","kind":"PJ","legalName":"Synthetic entity","document":null,
        "phone":"","address":"","city":"","state":"RS","postalCode":""}
        """;}
    private String projectFields(UUID owner){return """
        {"title":"Synthetic campaign","description":"Scope","ownerId":"%s","priority":"NORMAL","startOn":"2026-12-01","dueOn":"2027-01-31"}
        """.formatted(owner);}
    private String taskFields(UUID owner,String due){return """
        {"title":"Design task","description":"Test task","assigneeId":"%s","priority":"HIGH","dueOn":"%s"}
        """.formatted(owner,due);}
    @Test void lifecycleAndAuthorization()throws Exception{
        UUID adminId=user("ADMIN"),staffId=user("STAFF"),otherId=user("STAFF");
        var admin=browser();var staff=browser();var other=browser();var anon=browser();
        login(admin,adminId);login(staff,staffId);login(other,otherId);
        UUID customer=UUID.randomUUID();
        // Reuse the pre-M19 customer shape produced by CRM conversion.
        db.update("insert into mozart.crm_customer(id,email,display_name,company) values (?,?,?,?)",customer,customer+"@example.invalid","Converted customer","Existing company");
        assertThat(get(admin,"ops/customers").body()).contains(customer.toString(),"UNDEFINED");
        assertThat(get(staff,"ops/customers").statusCode()).isEqualTo(403);
        assertThat(get(anon,"ops/projects").statusCode()).isEqualTo(403);
        String edit="{\"fields\":"+customerFields()+",\"version\":0}";
        assertThat(post(admin,"ops/customers/"+customer+"/update",edit).statusCode()).isEqualTo(204);
        assertThat(post(admin,"ops/customers/"+customer+"/update",edit).statusCode()).isEqualTo(409);
        assertThat(get(admin,"ops/customers/"+customer+"/history").body()).contains("CUSTOMER_UPDATED");
        String projectPayload="{\"customerId\":\""+customer+"\",\"fields\":"+projectFields(adminId)+"}";
        assertThat(post(staff,"ops/projects",projectPayload).statusCode()).isEqualTo(403);
        var made=post(admin,"ops/projects",projectPayload);assertThat(made.statusCode()).isEqualTo(201);
        String project=field(made.body(),"id"),pp="ops/projects/"+project;
        assertThat(get(other,pp).statusCode()).isEqualTo(404);
        assertThat(post(admin,pp+"/tasks",taskFields(staffId,"2027-02-01")).statusCode()).isEqualTo(400);
        var madeTask=post(admin,pp+"/tasks",taskFields(staffId,"2027-01-10"));assertThat(madeTask.statusCode()).isEqualTo(201);
        String task=field(madeTask.body(),"id"),tp="ops/tasks/"+task;
        assertThat(get(staff,pp).statusCode()).isEqualTo(200);
        assertThat(get(other,pp+"/tasks").statusCode()).isEqualTo(404);
        assertThat(get(staff,pp).body()).doesNotContain(customer+"@example.invalid","document");
        assertThat(post(other,tp+"/status","{\"status\":\"DOING\",\"version\":0}").statusCode()).isEqualTo(404);
        assertThat(post(staff,tp+"/status","{\"status\":\"DONE\",\"version\":0}").statusCode()).isEqualTo(403);
        assertThat(post(staff,tp+"/status","{\"status\":\"DOING\",\"version\":0}").statusCode()).isEqualTo(204);
        assertThat(post(staff,tp+"/status","{\"status\":\"REVIEW\",\"version\":0}").statusCode()).isEqualTo(409);
        String completion="{\"fields\":"+projectFields(adminId)+",\"status\":\"DONE\",\"version\":0}";
        assertThat(post(admin,pp+"/update",completion).statusCode()).isEqualTo(409);
        assertThat(post(staff,tp+"/deliverables","{\"title\":\"v1\",\"artifactUrl\":\"http://example.invalid/file\"}").statusCode()).isEqualTo(400);
        String submission="{\"title\":\"Version 1\",\"artifactUrl\":\"https://example.invalid/file\"}";
        var submitted=post(staff,tp+"/deliverables",submission);assertThat(submitted.statusCode()).isEqualTo(201);
        String delivery="ops/deliverables/"+field(submitted.body(),"id")+"/review";
        assertThat(get(other,tp+"/deliverables").statusCode()).isEqualTo(404);
        assertThat(post(staff,tp+"/deliverables",submission).statusCode()).isEqualTo(409);
        assertThat(post(admin,tp+"/status","{\"status\":\"DONE\",\"version\":2}").statusCode()).isEqualTo(409);
        String approve="{\"status\":\"APPROVED\",\"note\":\"Reviewed\"}";
        assertThat(post(staff,delivery,approve).statusCode()).isEqualTo(403);
        assertThat(post(admin,delivery,"{\"status\":\"REJECTED\",\"note\":\"\"}").statusCode()).isEqualTo(400);
        assertThat(post(admin,delivery,approve).statusCode()).isEqualTo(204);
        assertThat(post(admin,delivery,approve).statusCode()).isEqualTo(409);
        assertThat(post(admin,tp+"/status","{\"status\":\"DONE\",\"version\":2}").statusCode()).isEqualTo(204);
        assertThat(post(admin,pp+"/update",completion).statusCode()).isEqualTo(204);
        assertThat(post(admin,pp+"/tasks",taskFields(staffId,"2027-01-10")).statusCode()).isEqualTo(409);
        assertThat(get(staff,pp+"/history").body()).contains("DELIVERABLE_REVIEWED","TASK_STATUS");
        assertThat(get(other,pp+"/history").statusCode()).isEqualTo(404);
        assertThat(get(admin,"ops/metrics").statusCode()).isEqualTo(200);
        assertThat(db.queryForObject("select status from mozart.ops_project where id=?",String.class,UUID.fromString(project))).isEqualTo("DONE");
    }
}
