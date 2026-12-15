package br.com.mozarts.identity;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PasswordRecoveryService {
    private final JdbcTemplate db;
    private final SecureRandom random=new SecureRandom();
    private final BCryptPasswordEncoder encoder=new BCryptPasswordEncoder(12);

    public PasswordRecoveryService(JdbcTemplate db) { this.db=db; }
    public record Delivery(UUID accountId,String email,String code) {}
    private record Target(UUID id,String email) {}

    private boolean consume(String scope,long bucket,int limit) {
        return !db.query("""
            insert into mozart.iam_login_limit(scope,bucket,attempts) values (?,?,1)
            on conflict(scope,bucket) do update set attempts=iam_login_limit.attempts+1
            where iam_login_limit.attempts < ?
            returning attempts
            """,(r,n)->r.getInt(1),scope,bucket,limit).isEmpty();
    }
    @Transactional
    public boolean allowRequest(String email) {
        long bucket=Instant.now().getEpochSecond()/300;
        if(!consume("reset:global",bucket,30)) return false;
        db.update("delete from mozart.iam_login_limit where bucket < ?",bucket-12);
        return consume("reset:"+IdentityService.hash(IdentityService.normalize(email)),bucket,2);
    }

    @Transactional
    public Optional<Delivery> issue(String email) {
        var rows=db.query("""
            select id,email from mozart.iam_account where email=? and active for update
            """,(r,n)->new Target(r.getObject("id",UUID.class),r.getString("email")),IdentityService.normalize(email));
        if(rows.isEmpty()) return Optional.empty();
        var target=rows.getFirst();
        byte[] bytes=new byte[32];random.nextBytes(bytes);
        String code=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.update("""
            insert into mozart.iam_password_reset(account_id,token_hash,expires_at)
            values (?,?,now()+interval '15 minutes')
            on conflict(account_id) do update set token_hash=excluded.token_hash,
                issued_at=now(),expires_at=excluded.expires_at
            """,target.id(),IdentityService.hash(code));
        event(target.id(),"RESET_ISSUED");
        return Optional.of(new Delivery(target.id(),target.email(),code));
    }

    @Transactional
    public void invalidateFailedDelivery(Delivery delivery) {
        // Do not invalidate any more recently issued code.
        db.update("delete from mozart.iam_password_reset where account_id=? and token_hash=?",
            delivery.accountId(),IdentityService.hash(delivery.code()));
    }

    @Transactional
    public void reset(String code,String password) {
        if(code==null || !code.matches("[A-Za-z0-9_-]{43}") || password==null || password.isBlank()
            || password.codePointCount(0,password.length())<14 || password.getBytes(StandardCharsets.UTF_8).length>72)
            throw invalid();
        String hash=IdentityService.hash(code);
        var targets=db.query("""
            select account_id from mozart.iam_password_reset where token_hash=? and expires_at>now()
            """,(r,n)->r.getObject(1,UUID.class),hash);
        if(targets.isEmpty()) throw invalid();
        UUID id=targets.getFirst();
        // Same lock ordering as login and account inactivation.
        var active=db.query("select active from mozart.iam_account where id=? for update",
            (r,n)->r.getBoolean(1),id);
        if(active.isEmpty() || !active.getFirst()) throw invalid();
        if(db.update("""
            delete from mozart.iam_password_reset where account_id=? and token_hash=? and expires_at>now()
            """,id,hash)!=1) throw invalid();
        db.update("update mozart.iam_account set password_hash=? where id=?",encoder.encode(password),id);
        db.update("delete from mozart.iam_session where account_id=?",id);
        event(id,"RESET_COMPLETED");
    }
    private void event(UUID id,String type) {
        db.update("insert into mozart.iam_auth_event(id,account_id,event_type) values (?,?,?)",UUID.randomUUID(),id,type);
    }
    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,"Código inválido, expirado ou senha fora dos requisitos.");
    }
}
