package br.com.mozarts;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.*;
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
class IdentityIntegrationTest {
    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    private final CookieManager cookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);
    private final HttpClient client=HttpClient.newBuilder().cookieHandler(cookies).build();
    private final String password="integration-test-password-2026";

    private HttpResponse<String> call(String method,String path,String body,String csrf) throws Exception {
        var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/"+path))
            .timeout(java.time.Duration.ofSeconds(15));
        if(csrf!=null) b.header("X-XSRF-TOKEN",csrf);
        if(body!=null) b.header("Content-Type","application/json");
        return client.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),
            HttpResponse.BodyHandlers.ofString());
    }
    private String csrf() throws Exception {
        var response=call("GET","csrf",null,null);
        assertThat(response.statusCode()).isEqualTo(200);
        var match=Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"").matcher(response.body());
        assertThat(match.find()).isTrue();
        return match.group(1);
    }
    private String user(String role) {
        var email=UUID.randomUUID()+"@example.invalid";
        db.update("insert into mozart.iam_account(id,email,display_name,password_hash,role) values (?,?,?,?,?)",
            UUID.randomUUID(),email,"Integration",new BCryptPasswordEncoder(12).encode(password),role);
        return email;
    }
    private String body(String email,String secret) {
        return "{\"email\":\""+email+"\",\"password\":\""+secret+"\"}";
    }

    @Test void staffCannotAdminAndLogoutRevokesToken() throws Exception {
        String email=user("STAFF");
        assertThat(call("GET","me",null,null).statusCode()).isEqualTo(403);
        assertThat(call("POST","login",body(email,password),null).statusCode()).isEqualTo(403);
        assertThat(call("POST","login",body(email,"wrong"),csrf()).statusCode()).isEqualTo(401);
        var login=call("POST","login",body(email,password),csrf());
        assertThat(login.statusCode()).isEqualTo(200);
        assertThat(login.headers().allValues("Set-Cookie").toString()).contains("HttpOnly","SameSite=Strict");
        var session=cookies.getCookieStore().getCookies().stream()
            .filter(c->c.getName().equals("MOZART_SESSION")).findFirst().orElseThrow();
        String raw=session.getValue();
        assertThat(call("GET","me",null,null).body()).contains(email,"STAFF");
        assertThat(call("GET","admin/check",null,null).statusCode()).isEqualTo(403);
        assertThat(call("POST","logout",null,csrf()).statusCode()).isEqualTo(204);
        var replay=HttpClient.newHttpClient().send(HttpRequest.newBuilder(
            URI.create("http://127.0.0.1:"+port+"/api/v1/auth/me"))
            .header("Cookie","MOZART_SESSION="+raw).GET().build(),HttpResponse.BodyHandlers.ofString());
        assertThat(replay.statusCode()).isEqualTo(403);
    }

    @Test void exhaustedAttemptBucketRejectsLogin() throws Exception {
        String email=user("STAFF");
        String scope="email:"+java.util.HexFormat.of().formatHex(java.security.MessageDigest
            .getInstance("SHA-256").digest(email.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        long bucket=java.time.Instant.now().getEpochSecond()/300;
        for(long b=bucket;b<=bucket+1;b++) {
            db.update("insert into mozart.iam_login_limit(scope,bucket,attempts) values (?,?,8)",scope,b);
        }
        assertThat(call("POST","login",body(email,password),csrf()).statusCode()).isEqualTo(429);
        assertThat(call("GET","me",null,null).statusCode()).isEqualTo(403);
    }

    @Test void adminRoleAllowsAdminCheck() throws Exception {
        String email=user("ADMIN");
        assertThat(call("POST","login",body(email,password),csrf()).statusCode()).isEqualTo(200);
        assertThat(call("GET","admin/check",null,null).statusCode()).isEqualTo(204);
        assertThat(call("POST","logout",null,csrf()).statusCode()).isEqualTo(204);
    }
}
