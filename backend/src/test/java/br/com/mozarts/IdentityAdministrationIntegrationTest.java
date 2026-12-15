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
    properties="mozart.iam.secure-cookies=false")
class IdentityAdministrationIntegrationTest {
    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    private static final String PASSWORD="integration-password-2026";
    private static final String AUTH="/api/v1/auth/";
    private static final String IAM="/api/v1/iam/";

    private HttpClient browser() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL))
            .connectTimeout(Duration.ofSeconds(5)).build();
    }
    private HttpResponse<String> request(HttpClient client,String method,String path,String body,String csrf) throws Exception {
        var builder=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(20));
        if(body!=null) builder.header("Content-Type","application/json");
        if(csrf!=null) builder.header("X-XSRF-TOKEN",csrf);
        return client.send(builder.method(method,body==null?HttpRequest.BodyPublishers.noBody():
            HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    private String field(String body,String name) {
        var match=Pattern.compile("\""+name+"\"\\s*:\\s*\"([^\"]+)\"").matcher(body);
        assertThat(match.find()).isTrue();
        return match.group(1);
    }
    private HttpResponse<String> post(HttpClient client,String path,String body) throws Exception {
        var csrf=request(client,"GET",AUTH+"csrf",null,null);
        assertThat(csrf.statusCode()).isEqualTo(200);
        return request(client,"POST",path,body,field(csrf.body(),"token"));
    }
    private String loginBody(String email) {
        return "{\"email\":\""+email+"\",\"password\":\""+PASSWORD+"\"}";
    }
    private String inviteBody(String email) {
        return "{\"email\":\""+email+"\",\"displayName\":\"Synthetic staff\",\"role\":\"STAFF\"}";
    }
    private String acceptBody(String code) {
        return "{\"code\":\""+code+"\",\"password\":\""+PASSWORD+"\"}";
    }
    @Test void invitationAndAccountLifecycleEnforceAuthorization() throws Exception {
        var admin=browser();
        var staff=browser();
        UUID adminId=UUID.randomUUID();
        String adminEmail=adminId+"@example.invalid";
        String staffEmail=UUID.randomUUID()+"@example.invalid";
        db.update("insert into mozart.iam_account(id,email,display_name,password_hash,role) values (?,?,?,?, 'ADMIN')",
            adminId,adminEmail,"Synthetic administrator",new BCryptPasswordEncoder(12).encode(PASSWORD));
        assertThat(post(admin,AUTH+"login",loginBody(adminEmail)).statusCode()).isEqualTo(200);
        assertThat(request(staff,"GET",IAM+"accounts",null,null).statusCode()).isEqualTo(403);
        assertThat(request(admin,"POST",IAM+"invitations",inviteBody(staffEmail),null).statusCode()).isEqualTo(403);
        var first=post(admin,IAM+"invitations",inviteBody(staffEmail));
        assertThat(first.statusCode()).isEqualTo(201);
        var second=post(admin,IAM+"invitations",inviteBody(staffEmail));
        assertThat(second.statusCode()).isEqualTo(201);
        String oldCode=field(first.body(),"code");
        String code=field(second.body(),"code");
        assertThat(code).isNotEqualTo(oldCode);
        var pending=request(admin,"GET",IAM+"invitations",null,null);
        assertThat(pending.body()).contains(staffEmail).doesNotContain(code,oldCode);
        assertThat(post(staff,AUTH+"accept-invite",acceptBody(oldCode)).statusCode()).isEqualTo(400);
        assertThat(post(staff,AUTH+"accept-invite",acceptBody(code)).statusCode()).isEqualTo(204);
        assertThat(post(staff,AUTH+"accept-invite",acceptBody(code)).statusCode()).isEqualTo(400);
        var login=post(staff,AUTH+"login",loginBody(staffEmail));
        assertThat(login.statusCode()).isEqualTo(200);
        String staffId=field(login.body(),"id");
        assertThat(request(staff,"GET",IAM+"accounts",null,null).statusCode()).isEqualTo(403);
        assertThat(post(staff,IAM+"invitations",inviteBody(UUID.randomUUID()+"@example.invalid")).statusCode()).isEqualTo(403);
        assertThat(post(admin,IAM+"accounts/"+adminId+"/state","{\"active\":false}").statusCode()).isEqualTo(409);
        assertThat(post(admin,IAM+"accounts/"+staffId+"/revoke-sessions","{}").statusCode()).isEqualTo(204);
        assertThat(request(staff,"GET",AUTH+"me",null,null).statusCode()).isEqualTo(403);
        assertThat(post(staff,AUTH+"login",loginBody(staffEmail)).statusCode()).isEqualTo(200);
        assertThat(post(admin,IAM+"accounts/"+staffId+"/state","{\"active\":false}").statusCode()).isEqualTo(204);
        assertThat(request(staff,"GET",AUTH+"me",null,null).statusCode()).isEqualTo(403);
        assertThat(post(staff,AUTH+"login",loginBody(staffEmail)).statusCode()).isEqualTo(401);
        assertThat(post(admin,IAM+"accounts/"+staffId+"/state","{\"active\":true}").statusCode()).isEqualTo(204);
        assertThat(post(staff,AUTH+"login",loginBody(staffEmail)).statusCode()).isEqualTo(200);
        assertThat(post(staff,AUTH+"logout","{}").statusCode()).isEqualTo(204);
        assertThat(post(admin,AUTH+"logout","{}").statusCode()).isEqualTo(204);
    }
}
