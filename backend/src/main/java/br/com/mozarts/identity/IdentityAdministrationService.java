package br.com.mozarts.identity;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class IdentityAdministrationService {
    private final JdbcTemplate db;
    private final SecureRandom random=new SecureRandom();
    private final BCryptPasswordEncoder encoder=new BCryptPasswordEncoder(12);
    public IdentityAdministrationService(JdbcTemplate db) { this.db=db; }

    public record AccountView(UUID id,String email,String displayName,String role,boolean active,OffsetDateTime createdAt) {}
    public record InvitationView(UUID id,String email,String displayName,String role,OffsetDateTime expiresAt) {}
    public record IssuedInvite(UUID id,String code,OffsetDateTime expiresAt) {}
    public record Page<T>(List<T> items, boolean hasMore) {}
    private record Invite(UUID id,String email,String name,String role,UUID issuer) {}

    private void lock() { db.query("select pg_advisory_xact_lock(62016001)",(r,n)->1); }
    private void requireAdmin(UUID actor) {
        // Serialize administrative mutations and recheck privileges inside their transaction.
        if (!Boolean.TRUE.equals(db.queryForObject("""
            select exists(select 1 from mozart.iam_account where id=? and active and role='ADMIN')
            """,Boolean.class,actor))) throw error(HttpStatus.FORBIDDEN,"Acesso negado.");
    }
    private static ResponseStatusException error(HttpStatus status,String text) {
        return new ResponseStatusException(status,text);
    }
    private void event(UUID actor,UUID subject,String action) {
        db.update("insert into mozart.iam_admin_event(id,actor_id,subject_id,action) values (?,?,?,?)",
            UUID.randomUUID(),actor,subject,action);
    }
    private static <T> Page<T> page(List<T> rows) {
        return new Page<>(rows.size()>50?List.copyOf(rows.subList(0,50)):rows,rows.size()>50);
    }
    @Transactional(readOnly=true)
    public Page<AccountView> accounts(UUID actor,int offset) {
        requireAdmin(actor);
        return page(db.query("""
            select id,email,display_name,role,active,created_at from mozart.iam_account
            order by created_at,id limit 51 offset ?
            """,(r,n)->new AccountView(r.getObject("id",UUID.class),r.getString("email"),r.getString("display_name"),
                r.getString("role"),r.getBoolean("active"),r.getObject("created_at",OffsetDateTime.class)),offset));
    }
    @Transactional(readOnly=true)
    public Page<InvitationView> invitations(UUID actor,int offset) {
        requireAdmin(actor);
        return page(db.query("""
            select id,email,display_name,role,expires_at from mozart.iam_invitation
            where expires_at>now() order by created_at,id limit 51 offset ?
            """,(r,n)->new InvitationView(r.getObject("id",UUID.class),r.getString("email"),r.getString("display_name"),
                r.getString("role"),r.getObject("expires_at",OffsetDateTime.class)),offset));
    }
    @Transactional
    public IssuedInvite invite(UUID actor,String email,String name,String role) {
        lock();requireAdmin(actor);
        String normalized=IdentityService.normalize(email);
        if (!normalized.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+") || normalized.length()>254 ||
            name.isBlank() || name.length()>120 || !List.of("ADMIN","STAFF").contains(role))
            throw error(HttpStatus.BAD_REQUEST,"Dados inválidos.");
        if (Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from mozart.iam_account where email=?)",Boolean.class,normalized)))
            throw error(HttpStatus.CONFLICT,"Já existe uma conta para este e-mail.");
        byte[] bytes=new byte[32];random.nextBytes(bytes);
        String code=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var issued=db.queryForObject("""
            insert into mozart.iam_invitation(id,email,display_name,role,token_hash,issued_by,expires_at)
            values (?,?,?,?,?,?,now()+interval '24 hours')
            on conflict(email) do update set display_name=excluded.display_name,role=excluded.role,
                token_hash=excluded.token_hash,issued_by=excluded.issued_by,created_at=now(),expires_at=excluded.expires_at
            returning id,expires_at
            """,(r,n)->new IssuedInvite(r.getObject("id",UUID.class),code,r.getObject("expires_at",OffsetDateTime.class)),
            UUID.randomUUID(),normalized,name.strip(),role,IdentityService.hash(code),actor);
        event(actor,issued.id(),"INVITE");
        return issued;
    }
    @Transactional
    public void accept(String code,String password) {
        if (!code.matches("[A-Za-z0-9_-]{43}") || password.isBlank() ||
            password.codePointCount(0,password.length())<14 || password.getBytes(StandardCharsets.UTF_8).length>72)
            throw error(HttpStatus.BAD_REQUEST,"Convite ou senha inválidos.");
        String hash=IdentityService.hash(code);
        // Reject unknown codes before taking the administrative lock.
        if(!Boolean.TRUE.equals(db.queryForObject("""
            select exists(select 1 from mozart.iam_invitation where token_hash=? and expires_at>now())
            """,Boolean.class,hash))) throw error(HttpStatus.BAD_REQUEST,"Convite inválido ou expirado.");
        lock();
        var rows=db.query("""
            select i.id,i.email,i.display_name,i.role,i.issued_by from mozart.iam_invitation i
            join mozart.iam_account a on a.id=i.issued_by
            where i.token_hash=? and i.expires_at>now() and a.active and a.role='ADMIN'
            """,(r,n)->new Invite(r.getObject("id",UUID.class),r.getString("email"),r.getString("display_name"),
                r.getString("role"),r.getObject("issued_by",UUID.class)),hash);
        if(rows.isEmpty()) throw error(HttpStatus.BAD_REQUEST,"Convite inválido ou expirado.");
        var invite=rows.getFirst();
        UUID id=UUID.randomUUID();
        int inserted=db.update("""
            insert into mozart.iam_account(id,email,display_name,password_hash,role) values (?,?,?,?,?)
            on conflict(email) do nothing
            """,id,invite.email(),invite.name(),encoder.encode(password),invite.role());
        if(inserted!=1) throw error(HttpStatus.BAD_REQUEST,"Convite inválido ou expirado.");
        db.update("delete from mozart.iam_invitation where id=?",invite.id());
        event(id,id,"ACCEPT_INVITE");
    }
    @Transactional
    public void cancel(UUID actor,UUID id) {
        lock();requireAdmin(actor);
        if(db.update("delete from mozart.iam_invitation where id=?",id)!=1)
            throw error(HttpStatus.NOT_FOUND,"Convite não encontrado.");
        event(actor,id,"CANCEL_INVITE");
    }
    private void lockTarget(UUID id) {
        if(db.query("select id from mozart.iam_account where id=? for update",(r,n)->r.getObject(1),id).isEmpty())
            throw error(HttpStatus.NOT_FOUND,"Conta não encontrada.");
    }
    @Transactional
    public void state(UUID actor,UUID id,boolean active) {
        lock();requireAdmin(actor);
        if(actor.equals(id)) throw error(HttpStatus.CONFLICT,"Não é possível alterar o estado da própria conta.");
        lockTarget(id);
        db.update("update mozart.iam_account set active=? where id=?",active,id);
        if(!active) {
            db.update("delete from mozart.iam_session where account_id=?",id);
            db.update("delete from mozart.iam_invitation where issued_by=?",id);
            db.update("delete from mozart.iam_password_reset where account_id=?",id);
        }
        event(actor,id,active?"ENABLE":"DISABLE");
    }
    @Transactional
    public void revoke(UUID actor,UUID id) {
        lock();requireAdmin(actor);
        lockTarget(id);
        db.update("delete from mozart.iam_session where account_id=?",id);
        event(actor,id,"REVOKE_SESSIONS");
    }
}
