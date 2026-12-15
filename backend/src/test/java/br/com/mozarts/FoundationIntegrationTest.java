package br.com.mozarts;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FoundationIntegrationTest {
    @LocalServerPort int port;
    @Autowired DataSource dataSource;
    private final HttpClient client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5)).build();

    private HttpResponse<String> request(String method, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .timeout(Duration.ofSeconds(10))
            .method(method, HttpRequest.BodyPublishers.noBody()).build(),
            HttpResponse.BodyHandlers.ofString());
    }

    @Test void healthIncludesDatabaseWithoutExposingDetails() throws Exception {
        var response = request("GET", "/api/actuator/health");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("UP").doesNotContain("components", "details", "postgres");
    }

    @Test void publicStatusHasStableContract() throws Exception {
        var response = request("GET", "/api/v1/status");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("mozarts-api", "apiVersion", "v1");
    }

    @Test void unapprovedEndpointsAndMethodsAreDenied() throws Exception {
        for (String path : new String[]{"/api/v1/users", "/api/actuator/env", "/api/actuator/health/db", "/api/v1/leads"}) {
            var response = request("GET", path);
            assertThat(response.statusCode()).isEqualTo(403);
            assertThat(response.headers().firstValue("Content-Type").orElse("")).contains("application/problem+json");
        }
        assertThat(request("POST", "/api/v1/status").statusCode()).isEqualTo(403);
    }

    @Test void runtimeRoleCannotCreateSchemaObjectsOrReadMigrationHistory() throws Exception {
        try (var connection = dataSource.getConnection();
             var statement = connection.createStatement();
             var result = statement.executeQuery("""
                 select current_user, has_schema_privilege(current_user, 'mozart', 'CREATE'),
                        has_table_privilege(current_user, 'mozart.flyway_schema_history', 'SELECT'),
                        (select rolsuper from pg_roles where rolname = current_user)
                 """)) {
            assertThat(result.next()).isTrue();
            assertThat(result.getString(1)).isEqualTo("mozart_runtime");
            assertThat(result.getBoolean(2)).isFalse();
            assertThat(result.getBoolean(3)).isFalse();
            assertThat(result.getBoolean(4)).isFalse();
        }
    }
}
