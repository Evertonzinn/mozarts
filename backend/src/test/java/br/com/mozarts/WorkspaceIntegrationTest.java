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
    properties={"mozart.iam.secure-cookies=false","mozart.mail.enabled=false"})
class WorkspaceIntegrationTest {
    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    private static final String PASSWORD="synthetic-workspace-password-2026";
    private static final String AUTH="/api/v1/auth/";
    private static final String WS="/api/v1/workspace/";

    private HttpClient browser() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL))
            .connectTimeout(Duration.ofSeconds(5)).build();
    }
    private HttpResponse<String> request(HttpClient client,String method,String path,String body,String csrf) throws Exception {
        var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(20));
        if(body!=null)b.header("Content-Type","application/json");
        if(csrf!=null)b.header("X-XSRF-TOKEN",csrf);
        return client.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():
            HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    private String field(String body,String name) {
        var matcher=Pattern.compile("\""+name+"\"\\s*:\\s*\"([^\"]+)\"").matcher(body);
        assertThat(matcher.find()).isTrue();return matcher.group(1);
    }
    private long number(String body,String name) {
        var matcher=Pattern.compile("\""+name+"\"\\s*:\\s*(\\d+)").matcher(body);
        assertThat(matcher.find()).isTrue();return Long.parseLong(matcher.group(1));
    }
    private HttpResponse<String> get(HttpClient client,String path) throws Exception {
        return request(client,"GET",path,null,null);
    }
    private HttpResponse<String> post(HttpClient client,String path,String body) throws Exception {
        var csrf=get(client,AUTH+"csrf");
        assertThat(csrf.statusCode()).isEqualTo(200);
        return request(client,"POST",path,body,field(csrf.body(),"token"));
    }
    private UUID user(String role) {
        UUID id=UUID.randomUUID();
        db.update("insert into mozart.iam_account(id,email,display_name,password_hash,role) values (?,?,?,?,?)",
            id,id+"@example.invalid","Synthetic workspace user",new BCryptPasswordEncoder(12).encode(PASSWORD),role);
        return id;
    }
    private void login(HttpClient client,UUID id) throws Exception {
        assertThat(post(client,AUTH+"login","{\"email\":\""+id+"@example.invalid\",\"password\":\""+PASSWORD+"\"}").statusCode()).isEqualTo(200);
    }
    @Test void workspaceAuthorizationSettingsAuditAndOwnNotifications() throws Exception {
        UUID adminId=user("ADMIN"),staffId=user("STAFF");
        var admin=browser();var staff=browser();var anonymous=browser();
        assertThat(get(anonymous,WS+"capabilities").statusCode()).isEqualTo(403);
        login(admin,adminId);login(staff,staffId);
        assertThat(get(admin,WS+"capabilities").body()).contains("dashboard:read","audit:read");
        assertThat(get(staff,WS+"capabilities").body()).contains("profile:manage").doesNotContain("dashboard:read","audit:read");
        for(String route:new String[]{"dashboard","settings","audit","audit?category=ADMIN"})
            assertThat(get(staff,WS+route).statusCode()).isEqualTo(403);
        assertThat(get(admin,WS+"dashboard").statusCode()).isEqualTo(200);
        var metrics=get(admin,WS+"dashboard");
        assertThat(number(metrics.body(),"activeAccounts")).isEqualTo(
            db.queryForObject("select count(*) from mozart.iam_account where active",Long.class));
        var initial=get(admin,WS+"settings");assertThat(initial.statusCode()).isEqualTo(200);
        long version=number(initial.body(),"version");
        String settings="{\"displayName\":\"Synthetic agency\",\"contactEmail\":\"\",\"contactPhone\":\"\",\"version\":"+version+"}";
        assertThat(post(staff,WS+"settings",settings).statusCode()).isEqualTo(403);
        assertThat(request(admin,"POST",WS+"settings",settings,null).statusCode()).isEqualTo(403);
        assertThat(post(admin,WS+"settings",settings).statusCode()).isEqualTo(200);
        assertThat(post(admin,WS+"settings",settings).statusCode()).isEqualTo(409);
        var audit=get(admin,WS+"audit?category=ADMIN");
        assertThat(audit.statusCode()).isEqualTo(200);
        assertThat(audit.body()).contains("SETTINGS_UPDATED").doesNotContain(PASSWORD,"passwordHash","tokenHash");
        UUID foreignEvent=UUID.randomUUID(),ownEvent=UUID.randomUUID();
        db.update("insert into mozart.iam_auth_event(id,account_id,event_type) values (?,?,'LOGIN_OK')",foreignEvent,adminId);
        db.update("insert into mozart.iam_auth_event(id,account_id,event_type) values (?,?,'RESET_COMPLETED')",ownEvent,staffId);
        var notices=get(staff,WS+"notifications");
        assertThat(notices.statusCode()).isEqualTo(200);
        assertThat(notices.body()).contains(ownEvent.toString()).doesNotContain(foreignEvent.toString());
        long unread=number(notices.body(),"unread");
        assertThat(post(staff,WS+"notifications/"+foreignEvent+"/read","{}").statusCode()).isEqualTo(404);
        assertThat(post(staff,WS+"notifications/"+ownEvent+"/read","{}").statusCode()).isEqualTo(204);
        assertThat(post(staff,WS+"notifications/"+ownEvent+"/read","{}").statusCode()).isEqualTo(204);
        assertThat(number(get(staff,WS+"notifications").body(),"unread")).isEqualTo(unread-1);
        var profile=post(staff,WS+"profile","{\"displayName\":\"Updated staff\"}");
        assertThat(profile.statusCode()).isEqualTo(200);
        assertThat(get(staff,AUTH+"me").body()).contains("Updated staff","STAFF");
        assertThat(db.queryForObject("select display_name from mozart.iam_account where id=?",String.class,adminId)).isEqualTo("Synthetic workspace user");
        assertThat(get(admin,WS+"audit?category=AUTH").body()).contains("PROFILE_UPDATED");
    }
}
