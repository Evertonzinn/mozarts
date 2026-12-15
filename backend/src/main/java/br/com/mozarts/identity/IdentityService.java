package br.com.mozarts.identity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IdentityService {
    private final JdbcTemplate db;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);
    private final SecureRandom random = new SecureRandom();
    private final String dummyHash = encoder.encode(UUID.randomUUID().toString());

    public IdentityService(JdbcTemplate db) { this.db = db; }

    public record Account(UUID id, String email, String displayName, String role) {}
    public record Login(Account account, String token) {}
    private record Credential(Account account, String hash, boolean active) {}

    static String normalize(String email) { return email.strip().toLowerCase(Locale.ROOT); }
    static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static boolean validPassword(String password) {
        return password != null && password.getBytes(StandardCharsets.UTF_8).length <= 72
            && !password.isBlank();
    }
    private static Account account(java.sql.ResultSet r) throws java.sql.SQLException {
        return new Account(r.getObject("id", UUID.class), r.getString("email"),
            r.getString("display_name"), r.getString("role"));
    }

    @Transactional
    public void bootstrap(String email, String name, String password) {
        String normalized = normalize(email);
        if (normalized.length() > 254 || !normalized.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")
            || name.isBlank() || name.length() > 120 || !validPassword(password)
            || password.codePointCount(0, password.length()) < 14) {
            throw new IllegalArgumentException("Dados inválidos; senha de 14 caracteres ou mais, até 72 bytes UTF-8.");
        }
        db.query("select pg_advisory_xact_lock(62016001)", (r, n) -> 1);
        if (db.queryForObject("select exists(select 1 from mozart.iam_account)", Boolean.class)) {
            throw new IllegalStateException("Bootstrap recusado: já existem contas.");
        }
        UUID id = UUID.randomUUID();
        db.update("insert into mozart.iam_account(id,email,display_name,password_hash,role) values (?,?,?,?, 'ADMIN')",
            id, normalized, name.strip(), encoder.encode(password));
        event(id, "BOOTSTRAP");
    }

    private boolean consume(String scope, long bucket, int maximum) {
        return !db.query("""
            insert into mozart.iam_login_limit(scope,bucket,attempts) values (?,?,1)
            on conflict(scope,bucket) do update set attempts=iam_login_limit.attempts+1
            where iam_login_limit.attempts < ?
            returning attempts
            """, (r, n) -> r.getInt(1), scope, bucket, maximum).isEmpty();
    }

    // Separate transaction: failed credentials must not undo the attempt counter.
    @Transactional
    public boolean allowAttempt(String email) {
        long bucket = Instant.now().getEpochSecond() / 300;
        if (!consume("global", bucket, 100)) return false;
        db.update("delete from mozart.iam_login_limit where bucket < ?", bucket - 12);
        return consume("email:" + hash(normalize(email)), bucket, 8);
    }

    @Transactional
    public Optional<Login> login(String email, String password) {
        var credentials = db.query("""
            select id,email,display_name,role,password_hash,active from mozart.iam_account where email=? for update
            """, (r,n) -> new Credential(account(r),r.getString("password_hash"),r.getBoolean("active")),
            normalize(email));
        Credential credential = credentials.isEmpty() ? null : credentials.getFirst();
        boolean valid = validPassword(password);
        boolean matches = encoder.matches(valid ? password : "invalid-password", credential == null ? dummyHash : credential.hash());
        if (!valid || !matches || credential == null || !credential.active()) {
            event(credential == null ? null : credential.account().id(), "LOGIN_FAILED");
            return Optional.empty();
        }
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.update("delete from mozart.iam_session where expires_at <= now()");
        db.update("""
            insert into mozart.iam_session(token_hash,account_id,expires_at)
            values (?,?,now()+interval '8 hours')
            """, hash(token), credential.account().id());
        event(credential.account().id(), "LOGIN_OK");
        return Optional.of(new Login(credential.account(), token));
    }

    @Transactional(readOnly=true)
    public Optional<Account> resolve(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) return Optional.empty();
        return db.query("""
            select a.id,a.email,a.display_name,a.role from mozart.iam_session s
            join mozart.iam_account a on a.id=s.account_id
            where s.token_hash=? and s.expires_at>now() and a.active
            """, (r,n) -> account(r), hash(token)).stream().findFirst();
    }

    @Transactional
    public void logout(String token, UUID accountId) {
        if (token != null) db.update("delete from mozart.iam_session where token_hash=? and account_id=?", hash(token),accountId);
        event(accountId, "LOGOUT");
    }

    private void event(UUID accountId,String type) {
        db.update("insert into mozart.iam_auth_event(id,account_id,event_type) values (?,?,?)",
            UUID.randomUUID(),accountId,type);
    }
}
