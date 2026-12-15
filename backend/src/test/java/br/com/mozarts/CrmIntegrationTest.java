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
    properties={"mozart.iam.secure-cookies=false","mozart.mail.enabled=false","mozart.crm.public-enabled=true"})
class CrmIntegrationTest {
    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    private static final String PASSWORD="synthetic-crm-password-2026";
    private static final String API="/api/v1/";
    private HttpClient browser(){
        return HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL))
            .connectTimeout(Duration.ofSeconds(5)).build();
    }
    private HttpResponse<String> request(HttpClient client,String method,String path,String body,String csrf)throws Exception{
        var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+API+path)).timeout(Duration.ofSeconds(20));
        if(body!=null)b.header("Content-Type","application/json");
        if(csrf!=null)b.header("X-XSRF-TOKEN",csrf);
        return client.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():
            HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    private String field(String body,String name){
        var m=Pattern.compile("\""+name+"\"\\s*:\\s*\"([^\"]+)\"").matcher(body);
        assertThat(m.find()).isTrue();return m.group(1);
    }
    private HttpResponse<String> get(HttpClient c,String p)throws Exception{return request(c,"GET",p,null,null);}
    private HttpResponse<String> post(HttpClient c,String p,String body)throws Exception{
        var csrf=get(c,"auth/csrf");
        assertThat(csrf.statusCode()).isEqualTo(200);
        return request(c,"POST",p,body,field(csrf.body(),"token"));
    }
    private UUID user(String role){
        UUID id=UUID.randomUUID();
        db.update("insert into mozart.iam_account(id,email,display_name,password_hash,role) values (?,?,?,?,?)",
            id,id+"@example.invalid","Synthetic CRM account",new BCryptPasswordEncoder(12).encode(PASSWORD),role);
        return id;
    }
    private void login(HttpClient c,UUID id)throws Exception{
        assertThat(post(c,"auth/login","{\"email\":\""+id+"@example.invalid\",\"password\":\""+PASSWORD+"\"}").statusCode()).isEqualTo(200);
    }
    private String briefing(UUID id,String email,boolean consent,String trap){
        return "{\"requestId\":\""+id+"\",\"displayName\":\"Synthetic prospect\",\"email\":\""+email+
            "\",\"company\":\"Synthetic company\",\"service\":\"Design e identidade\",\"briefing\":\"Synthetic project\",\"consent\":"+consent+",\"honeypot\":\""+trap+"\"}";
    }
    private String update(UUID owner,String stage,long version){
        return "{\"stage\":\""+stage+"\",\"ownerId\":\""+owner+"\",\"followUpAt\":null,\"version\":"+version+"}";
    }
    @Test void publicCaptureAndCommercialLifecycleRespectAccountScope()throws Exception{
        var anonymous=browser();var admin=browser();var staff=browser();var other=browser();
        UUID adminId=user("ADMIN"),staffId=user("STAFF"),otherId=user("STAFF");
        login(admin,adminId);login(staff,staffId);login(other,otherId);
        UUID requestId=UUID.randomUUID();String email=requestId+"@example.invalid";
        String payload=briefing(requestId,email,true,"");
        assertThat(get(anonymous,"public/briefing/status").body()).contains("true");
        assertThat(request(anonymous,"POST","public/briefing",payload,null).statusCode()).isEqualTo(403);
        assertThat(post(anonymous,"public/briefing",briefing(requestId,email,false,"")).statusCode()).isEqualTo(400);
        assertThat(post(anonymous,"public/briefing",briefing(requestId,email,true,"bot")).statusCode()).isEqualTo(400);
        var accepted=post(anonymous,"public/briefing",payload);
        assertThat(accepted.statusCode()).isEqualTo(202);
        assertThat(accepted.body()).contains("accepted").doesNotContain(email);
        assertThat(post(anonymous,"public/briefing",payload).statusCode()).isEqualTo(202);
        assertThat(post(anonymous,"public/briefing",payload.replace("Synthetic project","Different project")).statusCode()).isEqualTo(409);
        assertThat(db.queryForObject("select count(*) from mozart.crm_lead where request_id=?",Long.class,requestId)).isEqualTo(1L);
        UUID lead=db.queryForObject("select id from mozart.crm_lead where request_id=?",UUID.class,requestId);
        assertThat(db.queryForObject("select consent_version from mozart.crm_lead where id=?",String.class,lead)).isEqualTo("briefing-v1");
        assertThat(get(anonymous,"crm/leads?stage=NEW").statusCode()).isEqualTo(403);
        assertThat(get(admin,"crm/leads?stage=NEW").body()).contains(lead.toString());
        assertThat(get(staff,"crm/leads?stage=NEW").body()).doesNotContain(lead.toString());
        String path="crm/leads/"+lead;
        assertThat(get(staff,path+"/history").statusCode()).isEqualTo(404);
        assertThat(post(staff,path+"/note","{\"text\":\"Unauthorized\"}").statusCode()).isEqualTo(404);
        assertThat(post(admin,path+"/update",update(staffId,"CONTACTED",0)).statusCode()).isEqualTo(204);
        assertThat(post(admin,path+"/update",update(staffId,"CONTACTED",0)).statusCode()).isEqualTo(409);
        assertThat(get(staff,"crm/leads?stage=CONTACTED").body()).contains(lead.toString());
        assertThat(get(other,"crm/leads?stage=CONTACTED").body()).doesNotContain(lead.toString());
        assertThat(get(other,path+"/history").statusCode()).isEqualTo(404);
        assertThat(get(staff,"crm/owners").statusCode()).isEqualTo(403);
        assertThat(post(staff,path+"/update",update(otherId,"QUALIFIED",1)).statusCode()).isEqualTo(403);
        assertThat(post(staff,path+"/note","{\"text\":\"Call completed\"}").statusCode()).isEqualTo(204);
        assertThat(get(staff,path+"/history").body()).contains("Call completed");
        assertThat(post(staff,path+"/update",update(staffId,"QUALIFIED",1)).statusCode()).isEqualTo(204);
        assertThat(post(staff,path+"/convert","{\"version\":2}").statusCode()).isEqualTo(403);
        var conversion=post(admin,path+"/convert","{\"version\":2}");
        assertThat(conversion.statusCode()).isEqualTo(200);
        assertThat(post(admin,path+"/convert","{\"version\":2}").statusCode()).isEqualTo(409);
        assertThat(db.queryForObject("select stage from mozart.crm_lead where id=?",String.class,lead)).isEqualTo("WON");
        assertThat(db.queryForObject("select count(*) from mozart.crm_customer where email=?",Long.class,email)).isEqualTo(1L);
        assertThat(get(admin,"crm/metrics").body()).contains("conversionRate","won");
        assertThat(get(staff,"crm/leads?stage=WON").body()).contains(lead.toString());
    }
}
