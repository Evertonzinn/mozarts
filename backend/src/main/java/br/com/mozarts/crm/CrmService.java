package br.com.mozarts.crm;

import br.com.mozarts.identity.IdentityService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CrmService {
    private static final List<String> STAGES=List.of("NEW","CONTACTED","QUALIFIED","PROPOSAL","WON","LOST");
    private static final List<String> SERVICES=List.of("Design e identidade","Publicidade e performance","Sites e plataformas","Estratégia e crescimento");
    private final JdbcTemplate db;
    public CrmService(JdbcTemplate db){this.db=db;}
    public record Lead(UUID id,String source,String displayName,String email,String company,String service,String briefing,
        String stage,UUID ownerId,String ownerName,OffsetDateTime followUpAt,UUID customerId,long version,OffsetDateTime createdAt) {}
    public record Event(UUID id,String action,String detail,String actorName,OffsetDateTime occurredAt) {}
    public record Owner(UUID id,String displayName) {}
    public record Page<T>(List<T> items,boolean hasMore) {}
    public record Metrics(long total,long open,long won,long lost,long overdue,long newCount,java.math.BigDecimal conversionRate) {}
    private record Actor(UUID id,boolean admin) {}
    private record Locked(String stage,UUID ownerId,long version,String email,String name,String company) {}

    private static ResponseStatusException error(HttpStatus status,String message){return new ResponseStatusException(status,message);}
    private Actor actor(UUID id,boolean write) {
        var rows=db.query("select role from mozart.iam_account where id=? and active"+(write?" for update":""),
            (r,n)->r.getString(1),id);
        if(rows.isEmpty()||!List.of("ADMIN","STAFF").contains(rows.getFirst()))throw error(HttpStatus.FORBIDDEN,"Acesso negado.");
        return new Actor(id,rows.getFirst().equals("ADMIN"));
    }
    private static String email(String value){return value.strip().toLowerCase(Locale.ROOT);}
    private void validate(String name,String email,String service,String briefing) {
        if(name.isBlank()||briefing.isBlank()||!SERVICES.contains(service)||!email(email).matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))
            throw error(HttpStatus.BAD_REQUEST,"Confira os dados e o serviço selecionado.");
    }
    private void event(UUID lead,UUID actor,String action,String detail){
        db.update("insert into mozart.crm_event(id,lead_id,actor_id,action,detail) values (?,?,?,?,?)",UUID.randomUUID(),lead,actor,action,detail);
    }
    private boolean consume(String scope,long bucket,int limit){
        return !db.query("""
            insert into mozart.iam_login_limit(scope,bucket,attempts) values (?,?,1)
            on conflict(scope,bucket) do update set attempts=iam_login_limit.attempts+1
            where iam_login_limit.attempts < ? returning attempts
            """,(r,n)->r.getInt(1),scope,bucket,limit).isEmpty();
    }
    private static String hash(String value){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    @Transactional
    public boolean allowPublic(String email) {
        long bucket=Instant.now().getEpochSecond()/300;
        if(!consume("crm:global",bucket,50))return false;
        db.update("delete from mozart.iam_login_limit where bucket < ?",bucket-12);
        return consume("crm:"+hash(email(email)),bucket,3);
    }
    @Transactional
    public boolean capture(UUID requestId,String name,String email,String company,String service,String briefing){
        validate(name,email,service,briefing);
        UUID id=UUID.randomUUID();
        int inserted=db.update("""
            insert into mozart.crm_lead(id,request_id,source,display_name,email,company,service,briefing,consent_at,consent_version)
            values (?,?,'WEB',?,?,?,?,?,now(),'briefing-v1')
            on conflict(request_id) do nothing
            """,id,requestId,name.strip(),email(email),company.strip(),service,briefing.strip());
        if(inserted==1)event(id,null,"CREATED","Briefing institucional");
        else if(!Boolean.TRUE.equals(db.queryForObject("""
            select exists(select 1 from mozart.crm_lead where request_id=? and source='WEB'
                and display_name=? and email=? and company=? and service=? and briefing=?)
            """,Boolean.class,requestId,name.strip(),email(email),company.strip(),service,briefing.strip())))
            throw error(HttpStatus.CONFLICT,"Solicitação já processada com dados diferentes.");
        return inserted==1;
    }
    @Transactional
    public UUID create(UUID actorId,String name,String email,String company,String service,String briefing){
        Actor a=actor(actorId,true);validate(name,email,service,briefing);
        UUID id=UUID.randomUUID();
        db.update("""
            insert into mozart.crm_lead(id,source,display_name,email,company,service,briefing,owner_id)
            values (?,'MANUAL',?,?,?,?,?,?)
            """,id,name.strip(),email(email),company.strip(),service,briefing.strip(),a.id());
        event(id,a.id(),"CREATED","Cadastro manual");return id;
    }
    private static Lead map(java.sql.ResultSet r)throws java.sql.SQLException{
        return new Lead(r.getObject("id",UUID.class),r.getString("source"),r.getString("display_name"),r.getString("email"),
            r.getString("company"),r.getString("service"),r.getString("briefing"),r.getString("stage"),r.getObject("owner_id",UUID.class),
            r.getString("owner_name"),r.getObject("follow_up_at",OffsetDateTime.class),r.getObject("customer_id",UUID.class),
            r.getLong("version"),r.getObject("created_at",OffsetDateTime.class));
    }
    @Transactional(readOnly=true)
    public Page<Lead> list(UUID actorId,String stage,int page){
        Actor a=actor(actorId,false);
        if(!STAGES.contains(stage))throw error(HttpStatus.BAD_REQUEST,"Etapa inválida.");
        var rows=db.query("""
            select l.*,u.display_name as owner_name from mozart.crm_lead l
            left join mozart.iam_account u on u.id=l.owner_id
            where l.stage=? and (? or l.owner_id=?) order by l.created_at desc,l.id desc limit 21 offset ?
            """,(r,n)->map(r),stage,a.admin(),a.id(),page*20);
        return new Page<>(rows.size()>20?List.copyOf(rows.subList(0,20)):rows,rows.size()>20);
    }
    @Transactional(readOnly=true)
    public Metrics metrics(UUID actorId){
        Actor a=actor(actorId,false);
        return db.queryForObject("""
            select count(*) as total,count(*) filter(where stage not in ('WON','LOST')) as open,
            count(*) filter(where stage='WON') as won,count(*) filter(where stage='LOST') as lost,
            count(*) filter(where stage not in ('WON','LOST') and follow_up_at<=now()) as overdue,
            count(*) filter(where stage='NEW') as new_count,
            round(100.0 * count(*) filter(where stage='WON') / nullif(count(*) filter(where stage in ('WON','LOST')),0),1) as conversion_rate
            from mozart.crm_lead where (? or owner_id=?)
            """,(r,n)->new Metrics(r.getLong("total"),r.getLong("open"),r.getLong("won"),r.getLong("lost"),r.getLong("overdue"),r.getLong("new_count"),r.getBigDecimal("conversion_rate")),a.admin(),a.id());
    }
    @Transactional(readOnly=true)
    public List<Owner> owners(UUID actorId){
        if(!actor(actorId,false).admin())throw error(HttpStatus.FORBIDDEN,"Acesso negado.");
        return db.query("select id,display_name from mozart.iam_account where active order by display_name,id limit 500",
            (r,n)->new Owner(r.getObject("id",UUID.class),r.getString("display_name")));
    }
    private Locked locked(Actor a,UUID id){
        var rows=db.query("""
            select stage,owner_id,version,email,display_name,company from mozart.crm_lead
            where id=? and (? or owner_id=?) for update
            """,(r,n)->new Locked(r.getString("stage"),r.getObject("owner_id",UUID.class),r.getLong("version"),r.getString("email"),r.getString("display_name"),r.getString("company")),
            id,a.admin(),a.id());
        if(rows.isEmpty())throw error(HttpStatus.NOT_FOUND,"Oportunidade não encontrada.");
        return rows.getFirst();
    }
    @Transactional
    public void update(UUID actorId,UUID id,String stage,UUID ownerId,OffsetDateTime followUp,long version){
        Actor a=actor(actorId,true);Locked l=locked(a,id);
        if(l.version()!=version)throw error(HttpStatus.CONFLICT,"Oportunidade alterada. Atualize o painel.");
        if(l.stage().equals("WON")||!STAGES.contains(stage)||stage.equals("WON"))
            throw error(HttpStatus.CONFLICT,"Etapa inválida; use a conversão para concluir uma venda.");
        if(!a.admin()&&!java.util.Objects.equals(l.ownerId(),ownerId))throw error(HttpStatus.FORBIDDEN,"Atribuição restrita.");
        if(ownerId!=null&&!Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from mozart.iam_account where id=? and active)",Boolean.class,ownerId)))
            throw error(HttpStatus.BAD_REQUEST,"Responsável inativo ou inexistente.");
        db.update("update mozart.crm_lead set stage=?,owner_id=?,follow_up_at=?,version=version+1,updated_at=now() where id=?",
            stage,ownerId,stage.equals("LOST")?null:followUp,id);
        event(id,a.id(),"UPDATED","Etapa: "+l.stage()+" → "+stage+"; responsável: "+l.ownerId()+" → "+ownerId+"; retorno: "+(stage.equals("LOST")?null:followUp));
    }
    @Transactional
    public void note(UUID actorId,UUID id,String text){
        Actor a=actor(actorId,true);locked(a,id);
        if(text.isBlank())throw error(HttpStatus.BAD_REQUEST,"Registro vazio.");
        event(id,a.id(),"NOTE",text.strip());
    }
    @Transactional(readOnly=true)
    public Page<Event> history(UUID actorId,UUID id,int page){
        Actor a=actor(actorId,false);
        if(!Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from mozart.crm_lead where id=? and (? or owner_id=?))",Boolean.class,id,a.admin(),a.id())))
            throw error(HttpStatus.NOT_FOUND,"Oportunidade não encontrada.");
        var rows=db.query("""
            select e.id,e.action,e.detail,u.display_name as actor_name,e.occurred_at
            from mozart.crm_event e left join mozart.iam_account u on u.id=e.actor_id
            join mozart.crm_lead l on l.id=e.lead_id
            where e.lead_id=? and (? or l.owner_id=?) order by e.occurred_at desc,e.id desc limit 51 offset ?
            """,(r,n)->new Event(r.getObject("id",UUID.class),r.getString("action"),r.getString("detail"),r.getString("actor_name"),r.getObject("occurred_at",OffsetDateTime.class)),id,a.admin(),a.id(),page*50);
        return new Page<>(rows.size()>50?List.copyOf(rows.subList(0,50)):rows,rows.size()>50);
    }
    @Transactional
    public UUID convert(UUID actorId,UUID id,long version){
        Actor a=actor(actorId,true);
        if(!a.admin())throw error(HttpStatus.FORBIDDEN,"Conversão restrita.");
        Locked l=locked(a,id);
        if(l.version()!=version||!List.of("QUALIFIED","PROPOSAL").contains(l.stage()))throw error(HttpStatus.CONFLICT,"Qualifique a oportunidade antes de converter; atualize se necessário.");
        UUID customer=UUID.randomUUID();
        db.update("insert into mozart.crm_customer(id,email,display_name,company) values (?,?,?,?) on conflict(email) do nothing",customer,l.email(),l.name(),l.company());
        customer=db.queryForObject("select id from mozart.crm_customer where email=?",UUID.class,l.email());
        db.update("update mozart.crm_lead set stage='WON',customer_id=?,follow_up_at=null,version=version+1,updated_at=now() where id=?",customer,id);
        event(id,a.id(),"CONVERTED","Cliente vinculado: "+customer);return customer;
    }
}
