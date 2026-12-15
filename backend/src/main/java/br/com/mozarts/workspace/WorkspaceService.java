package br.com.mozarts.workspace;

import br.com.mozarts.identity.IdentityService;
import br.com.mozarts.identity.ModulePermissions;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class WorkspaceService {
    private static final UUID SETTINGS_ID=UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String NOTICE_FILTER="e.event_type in ('BOOTSTRAP','LOGIN_OK','RESET_ISSUED','RESET_COMPLETED','PROFILE_UPDATED','PROPOSAL_ACCEPTED') and e.occurred_at>=now()-interval '30 days'";
    private final JdbcTemplate db;
    public WorkspaceService(JdbcTemplate db) {this.db=db;}

    public record Capabilities(List<String> permissions) {}
    public record Dashboard(long activeAccounts,long inactiveAccounts,long activeAdmins,long pendingInvitations,
        long activeSessions,long successfulLogins24h,long failedLogins24h,long passwordResets24h) {}
    public record Settings(String displayName,String contactEmail,String contactPhone,long version,OffsetDateTime updatedAt) {}
    public record AuditItem(UUID id,String category,String action,UUID actorId,String actorName,UUID subjectId,OffsetDateTime occurredAt) {}
    public record Page<T>(List<T> items,boolean hasMore) {}
    public record Notification(UUID id,String action,OffsetDateTime occurredAt,boolean read) {}
    public record Notifications(List<Notification> items,long unread,boolean hasMore) {}

    private IdentityService.Account account(UUID id,boolean lock) {
        var rows=db.query("select id,email,display_name,role from mozart.iam_account where id=? and active"+(lock?" for update":""),
            (r,n)->new IdentityService.Account(r.getObject("id",UUID.class),r.getString("email"),r.getString("display_name"),r.getString("role")),id);
        if(rows.isEmpty()) throw denied();
        return rows.getFirst();
    }
    private static ResponseStatusException denied() {return new ResponseStatusException(HttpStatus.FORBIDDEN,"Acesso negado.");}
    private void require(UUID actor,String permission,boolean lock) {
        if(!ModulePermissions.forRole(account(actor,lock).role()).contains(permission)) throw denied();
    }
    @Transactional(readOnly=true)
    public Capabilities capabilities(UUID actor) {
        return new Capabilities(ModulePermissions.forRole(account(actor,false).role()));
    }

    @Transactional(readOnly=true)
    public Dashboard dashboard(UUID actor) {
        require(actor,"dashboard:read",false);
        return db.queryForObject("""
            select
              (select count(*) from mozart.iam_account where active) as active_accounts,
              (select count(*) from mozart.iam_account where not active) as inactive_accounts,
              (select count(*) from mozart.iam_account where active and role='ADMIN') as active_admins,
              (select count(*) from mozart.iam_invitation where expires_at>now()) as pending_invites,
              (select count(*) from mozart.iam_session s join mozart.iam_account a on a.id=s.account_id where a.active and s.expires_at>now()) as active_sessions,
              (select count(*) from mozart.iam_auth_event where event_type='LOGIN_OK' and occurred_at>=now()-interval '24 hours') as logins,
              (select count(*) from mozart.iam_auth_event where event_type='LOGIN_FAILED' and occurred_at>=now()-interval '24 hours') as failed,
              (select count(*) from mozart.iam_auth_event where event_type='RESET_COMPLETED' and occurred_at>=now()-interval '24 hours') as resets
            """,(r,n)->new Dashboard(r.getLong("active_accounts"),r.getLong("inactive_accounts"),r.getLong("active_admins"),
            r.getLong("pending_invites"),r.getLong("active_sessions"),r.getLong("logins"),r.getLong("failed"),r.getLong("resets")));
    }
    private Settings currentSettings() {
        return db.queryForObject("""
            select display_name,contact_email,contact_phone,version,updated_at from mozart.agency_settings where id=?
            """,(r,n)->new Settings(r.getString("display_name"),r.getString("contact_email"),r.getString("contact_phone"),
            r.getLong("version"),r.getObject("updated_at",OffsetDateTime.class)),SETTINGS_ID);
    }
    @Transactional(readOnly=true)
    public Settings settings(UUID actor) {
        require(actor,"settings:read",false);
        return currentSettings();
    }
    @Transactional
    public Settings saveSettings(UUID actor,String name,String email,String phone,long version) {
        require(actor,"settings:manage",true);
        if(name.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Nome inválido.");
        int changed=db.update("""
            update mozart.agency_settings set display_name=?,contact_email=?,contact_phone=?,version=version+1,
            updated_at=now(),updated_by=? where id=? and version=?
            """,name.strip(),email.strip(),phone.strip(),actor,SETTINGS_ID,version);
        if(changed!=1) throw new ResponseStatusException(HttpStatus.CONFLICT,"Configuração alterada por outro usuário. Atualize e tente novamente.");
        db.update("insert into mozart.iam_admin_event(id,actor_id,subject_id,action) values (?,?,?,'SETTINGS_UPDATED')",
            UUID.randomUUID(),actor,SETTINGS_ID);
        return currentSettings();
    }
    @Transactional
    public IdentityService.Account updateProfile(UUID actor,String name) {
        require(actor,"profile:manage",true);
        if(name.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Nome inválido.");
        db.update("update mozart.iam_account set display_name=? where id=?",name.strip(),actor);
        db.update("insert into mozart.iam_auth_event(id,account_id,event_type) values (?,?,'PROFILE_UPDATED')",UUID.randomUUID(),actor);
        return account(actor,false);
    }
    @Transactional(readOnly=true)
    public Page<AuditItem> audit(UUID actor,String category,int page) {
        require(actor,"audit:read",false);
        // Only one of two fixed queries; never interpolate caller-controlled SQL.
        String sql=switch(category) {
            case "AUTH" -> """
                select e.id,e.event_type as action,e.account_id as actor_id,a.display_name as actor_name,
                e.account_id as subject_id,e.occurred_at from mozart.iam_auth_event e
                left join mozart.iam_account a on a.id=e.account_id
                order by e.occurred_at desc,e.id desc limit 51 offset ?
                """;
            case "ADMIN" -> """
                select e.id,e.action,e.actor_id,a.display_name as actor_name,e.subject_id,e.occurred_at
                from mozart.iam_admin_event e join mozart.iam_account a on a.id=e.actor_id
                order by e.occurred_at desc,e.id desc limit 51 offset ?
                """;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Categoria inválida.");
        };
        var rows=db.query(sql,(r,n)->new AuditItem(r.getObject("id",UUID.class),category,r.getString("action"),
            r.getObject("actor_id",UUID.class),r.getString("actor_name"),r.getObject("subject_id",UUID.class),
            r.getObject("occurred_at",OffsetDateTime.class)),page*50);
        return new Page<>(rows.size()>50?List.copyOf(rows.subList(0,50)):rows,rows.size()>50);
    }
    @Transactional(readOnly=true)
    public Notifications notifications(UUID actor,int page) {
        require(actor,"notification:read",false);
        var rows=db.query("""
            select e.id,e.event_type,e.occurred_at,(r.event_id is not null) as is_read
            from mozart.iam_auth_event e left join mozart.iam_notification_read r
            on r.account_id=e.account_id and r.event_id=e.id where e.account_id=? and
            """+NOTICE_FILTER+" order by e.occurred_at desc,e.id desc limit 51 offset ?",
            (r,n)->new Notification(r.getObject("id",UUID.class),r.getString("event_type"),
                r.getObject("occurred_at",OffsetDateTime.class),r.getBoolean("is_read")),actor,page*50);
        Long unread=db.queryForObject("""
            select count(*) from mozart.iam_auth_event e left join mozart.iam_notification_read r
            on r.account_id=e.account_id and r.event_id=e.id where e.account_id=? and r.event_id is null and
            """+NOTICE_FILTER,Long.class,actor);
        return new Notifications(rows.size()>50?List.copyOf(rows.subList(0,50)):rows,unread,rows.size()>50);
    }
    @Transactional
    public void markRead(UUID actor,UUID eventId) {
        require(actor,"notification:manage",true);
        var ids=db.query("select e.id from mozart.iam_auth_event e where e.account_id=? and e.id=? and "+NOTICE_FILTER,
            (r,n)->r.getObject(1,UUID.class),actor,eventId);
        if(ids.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Notificação não encontrada.");
        db.update("insert into mozart.iam_notification_read(account_id,event_id) values (?,?) on conflict do nothing",actor,eventId);
    }
}
