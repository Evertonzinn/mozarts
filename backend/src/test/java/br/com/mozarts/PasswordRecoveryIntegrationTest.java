package br.com.mozarts;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import br.com.mozarts.identity.IdentityService;
import br.com.mozarts.identity.PasswordRecoveryService;
import br.com.mozarts.identity.RecoveryMailDispatcher;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties={"mozart.iam.secure-cookies=false","mozart.mail.enabled=false"})
class PasswordRecoveryIntegrationTest {
    @Autowired JdbcTemplate db;
    @Autowired IdentityService identity;
    @Autowired PasswordRecoveryService recovery;
    @Autowired RecoveryMailDispatcher mail;
    private static final String OLD="synthetic-old-password-2026";
    private static final String NEW="synthetic-new-password-2026";

    private String account(boolean active) {
        UUID id=UUID.randomUUID();
        String email=id+"@example.invalid";
        db.update("""
            insert into mozart.iam_account(id,email,display_name,password_hash,role,active)
            values (?,?,?,?, 'STAFF',?)
            """,id,email,"Synthetic reset user",new BCryptPasswordEncoder(12).encode(OLD),active);
        return email;
    }
    @Test void codeIsHashedSingleUseAndRevokesExistingSessions() {
        String email=account(true);
        var session=identity.login(email,OLD).orElseThrow();
        var first=recovery.issue(email).orElseThrow();
        var second=recovery.issue(email).orElseThrow();
        String stored=db.queryForObject("select token_hash from mozart.iam_password_reset where account_id=?",
            String.class,second.accountId());
        assertThat(stored).hasSize(64).isNotEqualTo(second.code());
        assertThatThrownBy(()->recovery.reset(first.code(),NEW)).isInstanceOf(ResponseStatusException.class);
        recovery.reset(second.code(),NEW);
        assertThat(identity.resolve(session.token())).isEmpty();
        assertThat(identity.login(email,OLD)).isEmpty();
        assertThat(identity.login(email,NEW)).isPresent();
        assertThatThrownBy(()->recovery.reset(second.code(),OLD)).isInstanceOf(ResponseStatusException.class);
    }
    @Test void unknownAndInactiveAccountsNeverReceiveCodes() {
        assertThat(recovery.issue(UUID.randomUUID()+"@example.invalid")).isEmpty();
        assertThat(recovery.issue(account(false))).isEmpty();
        assertThat(mail.enabled()).isFalse();
    }
    @Test void failedDeliveryInvalidatesOnlyMatchingToken() {
        String email=account(true);
        var old=recovery.issue(email).orElseThrow();
        var current=recovery.issue(email).orElseThrow();
        recovery.invalidateFailedDelivery(old);
        assertThat(db.queryForObject("select count(*) from mozart.iam_password_reset where account_id=?",
            Integer.class,current.accountId())).isEqualTo(1);
        recovery.invalidateFailedDelivery(current);
        assertThatThrownBy(()->recovery.reset(current.code(),NEW)).isInstanceOf(ResponseStatusException.class);
    }
    @Test void expiredCodeAndInactiveAccountCannotReset() {
        String email=account(true);
        var token=recovery.issue(email).orElseThrow();
        db.update("update mozart.iam_password_reset set issued_at=now()-interval '30 minutes',expires_at=now()-interval '1 minute' where account_id=?",token.accountId());
        assertThatThrownBy(()->recovery.reset(token.code(),NEW)).isInstanceOf(ResponseStatusException.class);
        var newToken=recovery.issue(email).orElseThrow();
        db.update("update mozart.iam_account set active=false where id=?",newToken.accountId());
        assertThatThrownBy(()->recovery.reset(newToken.code(),NEW)).isInstanceOf(ResponseStatusException.class);
    }
    @Test void exhaustedEmailBucketRejectsFurtherRequests() throws Exception {
        String email=UUID.randomUUID()+"@example.invalid";
        String scope="reset:"+java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
            .digest(email.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        long bucket=java.time.Instant.now().getEpochSecond()/300;
        for(long b=bucket;b<=bucket+1;b++) db.update(
            "insert into mozart.iam_login_limit(scope,bucket,attempts) values (?,?,2)",scope,b);
        assertThat(recovery.allowRequest(email)).isFalse();
    }
}
