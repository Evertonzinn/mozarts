package br.com.mozarts.ops;

import java.net.URI;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static br.com.mozarts.ops.OperationsController.*;

@Service
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class OperationsService {
    private final JdbcTemplate db;
    private static final List<String> PROJECT_STATES=List.of("PLANNED","ACTIVE","PAUSED","DONE","CANCELLED");
    private static final List<String> TASK_STATES=List.of("TODO","DOING","REVIEW","DONE");
    private static final List<String> PRIORITIES=List.of("LOW","NORMAL","HIGH","URGENT");
    private static final String SCOPE="(? or p.owner_id=? or exists(select 1 from mozart.ops_task x where x.project_id=p.id and x.assignee_id=?))";
    private static final String PROJECT_SELECT="""
        select p.*,c.display_name as customer_name,a.display_name as owner_name
        from mozart.ops_project p join mozart.crm_customer c on c.id=p.customer_id
        join mozart.iam_account a on a.id=p.owner_id
        """;
    public OperationsService(JdbcTemplate db){this.db=db;}
    public record Page<T>(List<T> items,boolean hasMore){}
    public record Customer(UUID id,String email,String displayName,String company,String kind,String legalName,String document,
        String phone,String address,String city,String state,String postalCode,long version,OffsetDateTime createdAt){}
    public record Project(UUID id,UUID customerId,String customerName,String title,String description,UUID ownerId,String ownerName,
        String status,String priority,LocalDate startOn,LocalDate dueOn,long version){}
    public record Task(UUID id,UUID projectId,String title,String description,UUID assigneeId,String assigneeName,
        String priority,String status,LocalDate dueOn,long version){}
    public record Deliverable(UUID id,UUID taskId,String title,String artifactUrl,UUID submittedBy,String submitterName,
        String status,String reviewNote,String reviewerName,OffsetDateTime createdAt,OffsetDateTime reviewedAt){}
    public record Event(UUID id,String action,UUID subjectId,String detail,String actorName,OffsetDateTime occurredAt){}
    public record Owner(UUID id,String displayName){}
    public record Metrics(long projects,long activeProjects,long overdueProjects,long tasks,long completedTasks,long overdueTasks,long pendingDeliverables){}
    private record Actor(UUID id,boolean admin){}
    private record TaskContext(Task task,Project project){}
    private static ResponseStatusException err(HttpStatus status,String text){return new ResponseStatusException(status,text);}
    private static <T> Page<T> page(List<T> rows){return new Page<>(rows.size()>50?List.copyOf(rows.subList(0,50)):rows,rows.size()>50);}
    private static <T> T one(List<T> rows){if(rows.isEmpty())throw err(HttpStatus.NOT_FOUND,"Registro não encontrado.");return rows.getFirst();}
    private boolean exists(String sql,Object... args){return Boolean.TRUE.equals(db.queryForObject(sql,Boolean.class,args));}
    private Actor actor(UUID id,boolean write,boolean admin){
        // Serialize M19 mutations. Reads use a consistent snapshot; write auth is rechecked in transaction.
        if(write)db.query("select pg_advisory_xact_lock(62019001)",(r,n)->1);
        var roles=db.query("select role from mozart.iam_account where id=? and active"+(write?" for update":""),(r,n)->r.getString(1),id);
        if(roles.isEmpty()||!List.of("ADMIN","STAFF").contains(roles.getFirst())||(admin&&!roles.getFirst().equals("ADMIN")))
            throw err(HttpStatus.FORBIDDEN,"Acesso negado.");
        return new Actor(id,roles.getFirst().equals("ADMIN"));
    }
    private void event(Actor a,UUID customer,UUID project,String action,UUID subject,String detail){
        db.update("insert into mozart.ops_event(id,customer_id,project_id,actor_id,action,subject_id,detail) values (?,?,?,?,?,?,?)",
            UUID.randomUUID(),customer,project,a.id(),action,subject,detail);
    }
    private void version(long actual,long expected){
        if(actual!=expected)throw err(HttpStatus.CONFLICT,"Registro alterado por outro usuário. Atualize e tente novamente.");
    }
    private void activeOwner(UUID id){
        if(!exists("select exists(select 1 from mozart.iam_account where id=? and active)",id))
            throw err(HttpStatus.BAD_REQUEST,"Responsável inativo ou inexistente.");
    }
    private static Customer customerRow(java.sql.ResultSet r)throws java.sql.SQLException{
        return new Customer(r.getObject("id",UUID.class),r.getString("email"),r.getString("display_name"),r.getString("company"),
            r.getString("kind"),r.getString("legal_name"),r.getString("document"),r.getString("phone"),r.getString("address"),
            r.getString("city"),r.getString("state"),r.getString("postal_code"),r.getLong("version"),r.getObject("created_at",OffsetDateTime.class));
    }
    private Customer customer(UUID id){return one(db.query("select * from mozart.crm_customer where id=?",(r,n)->customerRow(r),id));}
    public Page<Customer> customers(UUID actorId,String q,int page){
        actor(actorId,false,true);
        if(q.length()>120)throw err(HttpStatus.BAD_REQUEST,"Busca inválida.");
        return page(db.query("""
            select * from mozart.crm_customer where strpos(lower(display_name),lower(?))>0
            or strpos(lower(company),lower(?))>0 or strpos(email,lower(?))>0
            order by created_at desc,id desc limit 51 offset ?
            """,(r,n)->customerRow(r),q,q,q,page*50));
    }
    private String document(CustomerFields f){
        if(!List.of("UNDEFINED","PF","PJ").contains(f.kind()))throw err(HttpStatus.BAD_REQUEST,"Tipo de cliente inválido.");
        String doc=f.document()==null?"":f.document().strip().toUpperCase(Locale.ROOT).replaceAll("[. /-]","");
        if(doc.isEmpty())return null;
        if(!(f.kind().equals("PF")&&doc.matches("[0-9]{11}"))&&!(f.kind().equals("PJ")&&doc.matches("[A-Z0-9]{12}[0-9]{2}")))
            throw err(HttpStatus.BAD_REQUEST,"Formato de documento incompatível com o tipo de cliente.");
        return doc;
    }
    private String postal(CustomerFields f){
        String cep=f.postalCode().strip().replace("-","");
        if(!cep.isEmpty()&&!cep.matches("[0-9]{8}"))throw err(HttpStatus.BAD_REQUEST,"CEP inválido.");
        if(!f.state().isBlank()&&!List.of("AC","AL","AP","AM","BA","CE","DF","ES","GO","MA","MT","MS","MG","PA","PB","PR","PE","PI","RJ","RN","RS","RO","RR","SC","SP","SE","TO").contains(f.state().toUpperCase(Locale.ROOT)))
            throw err(HttpStatus.BAD_REQUEST,"UF inválida.");
        return cep;
    }
    @Transactional
    public UUID createCustomer(UUID actorId,NewCustomer r){
        Actor a=actor(actorId,true,true);UUID id=UUID.randomUUID();
        var f=r.fields();String doc=document(f),cep=postal(f);
        try{db.update("""
            insert into mozart.crm_customer(id,email,display_name,company,kind,legal_name,document,phone,address,city,state,postal_code)
            values (?,?,?,?,?,?,?,?,?,?,?,?)
            """,id,r.email().strip().toLowerCase(Locale.ROOT),f.displayName().strip(),f.company().strip(),f.kind(),f.legalName().strip(),doc,
            f.phone().strip(),f.address().strip(),f.city().strip(),f.state().strip().toUpperCase(Locale.ROOT),cep);}
        catch(DuplicateKeyException e){throw err(HttpStatus.CONFLICT,"E-mail ou documento já cadastrado.");}
        event(a,id,null,"CUSTOMER_CREATED",id,"Cadastro manual");return id;
    }
    @Transactional
    public void editCustomer(UUID actorId,UUID id,EditCustomer r){
        Actor a=actor(actorId,true,true);version(customer(id).version(),r.version());
        var f=r.fields();String doc=document(f),cep=postal(f);
        try{db.update("""
            update mozart.crm_customer set display_name=?,company=?,kind=?,legal_name=?,document=?,phone=?,address=?,city=?,state=?,postal_code=?,
            version=version+1,updated_at=now() where id=?
            """,f.displayName().strip(),f.company().strip(),f.kind(),f.legalName().strip(),doc,f.phone().strip(),f.address().strip(),f.city().strip(),
            f.state().strip().toUpperCase(Locale.ROOT),cep,id);}
        catch(DuplicateKeyException e){throw err(HttpStatus.CONFLICT,"Documento já cadastrado.");}
        event(a,id,null,"CUSTOMER_UPDATED",id,"Dados cadastrais atualizados");
    }
    public List<Owner> owners(UUID actorId){
        actor(actorId,false,true);
        return db.query("select id,display_name from mozart.iam_account where active order by display_name,id limit 500",
            (r,n)->new Owner(r.getObject(1,UUID.class),r.getString(2)));
    }
    private static Project projectRow(java.sql.ResultSet r)throws java.sql.SQLException{
        return new Project(r.getObject("id",UUID.class),r.getObject("customer_id",UUID.class),r.getString("customer_name"),
            r.getString("title"),r.getString("description"),r.getObject("owner_id",UUID.class),r.getString("owner_name"),
            r.getString("status"),r.getString("priority"),r.getObject("start_on",LocalDate.class),r.getObject("due_on",LocalDate.class),r.getLong("version"));
    }
    private Project project(Actor a,UUID id){
        return one(db.query(PROJECT_SELECT+" where p.id=? and "+SCOPE,(r,n)->projectRow(r),id,a.admin(),a.id(),a.id()));
    }
    public Project project(UUID actorId,UUID id){return project(actor(actorId,false,false),id);}
    public Page<Project> projects(UUID actorId,String status,int page){
        Actor a=actor(actorId,false,false);
        if(!status.isEmpty()&&!PROJECT_STATES.contains(status))throw err(HttpStatus.BAD_REQUEST,"Status inválido.");
        return page(db.query(PROJECT_SELECT+" where (?='' or p.status=?) and "+SCOPE+" order by p.due_on,p.id limit 51 offset ?",
            (r,n)->projectRow(r),status,status,a.admin(),a.id(),a.id(),page*50));
    }
    private void priority(String value){if(!PRIORITIES.contains(value))throw err(HttpStatus.BAD_REQUEST,"Prioridade inválida.");}
    private void validateProject(ProjectFields f){
        priority(f.priority());activeOwner(f.ownerId());
        if(f.dueOn().isBefore(f.startOn()))throw err(HttpStatus.BAD_REQUEST,"Prazo anterior ao início.");
    }
    private void writable(Project p){
        if(List.of("DONE","CANCELLED").contains(p.status()))throw err(HttpStatus.CONFLICT,"Projeto encerrado.");
    }
    @Transactional
    public UUID createProject(UUID actorId,NewProject r){
        Actor a=actor(actorId,true,true);customer(r.customerId());var f=r.fields();validateProject(f);
        UUID id=UUID.randomUUID();
        db.update("insert into mozart.ops_project(id,customer_id,title,description,owner_id,priority,start_on,due_on) values (?,?,?,?,?,?,?,?)",
            id,r.customerId(),f.title().strip(),f.description().strip(),f.ownerId(),f.priority(),f.startOn(),f.dueOn());
        event(a,null,id,"PROJECT_CREATED",id,"Projeto criado");return id;
    }
    @Transactional
    public void editProject(UUID actorId,UUID id,EditProject r){
        Actor a=actor(actorId,true,true);Project p=project(a,id);writable(p);version(p.version(),r.version());
        var f=r.fields();validateProject(f);
        if(!PROJECT_STATES.contains(r.status()))throw err(HttpStatus.BAD_REQUEST,"Status inválido.");
        if(exists("select exists(select 1 from mozart.ops_task where project_id=? and (due_on<? or due_on>?))",id,f.startOn(),f.dueOn()))
            throw err(HttpStatus.CONFLICT,"Prazo incompatível com tarefas existentes.");
        if(r.status().equals("DONE")&&exists("select exists(select 1 from mozart.ops_task where project_id=? and status<>'DONE')",id))
            throw err(HttpStatus.CONFLICT,"Conclua todas as tarefas antes de encerrar o projeto.");
        db.update("""
            update mozart.ops_project set title=?,description=?,owner_id=?,priority=?,start_on=?,due_on=?,status=?,
            version=version+1,updated_at=now() where id=?
            """,f.title().strip(),f.description().strip(),f.ownerId(),f.priority(),f.startOn(),f.dueOn(),r.status(),id);
        event(a,null,id,"PROJECT_UPDATED",id,"Status: "+p.status()+" → "+r.status()+"; responsável: "+f.ownerId()+"; prazo: "+f.dueOn());
    }
    private static Task taskRow(java.sql.ResultSet r)throws java.sql.SQLException{
        return new Task(r.getObject("id",UUID.class),r.getObject("project_id",UUID.class),r.getString("title"),r.getString("description"),
            r.getObject("assignee_id",UUID.class),r.getString("assignee_name"),r.getString("priority"),r.getString("status"),
            r.getObject("due_on",LocalDate.class),r.getLong("version"));
    }
    private static final String TASK_SELECT="select t.*,a.display_name as assignee_name from mozart.ops_task t join mozart.iam_account a on a.id=t.assignee_id";
    private TaskContext task(Actor a,UUID id,boolean own){
        Task t=one(db.query(TASK_SELECT+" where t.id=?",(r,n)->taskRow(r),id));
        Project p=project(a,t.projectId());
        if(own&&!a.admin()&&!t.assigneeId().equals(a.id()))throw err(HttpStatus.NOT_FOUND,"Registro não encontrado.");
        return new TaskContext(t,p);
    }
    public Page<Task> tasks(UUID actorId,UUID id,String status,int page){
        Actor a=actor(actorId,false,false);project(a,id);
        if(!status.isEmpty()&&!TASK_STATES.contains(status))throw err(HttpStatus.BAD_REQUEST,"Status inválido.");
        return page(db.query(TASK_SELECT+" where t.project_id=? and (?='' or t.status=?) order by t.due_on,t.id limit 51 offset ?",
            (r,n)->taskRow(r),id,status,status,page*50));
    }
    private void validateTask(Project p,TaskFields f){
        priority(f.priority());activeOwner(f.assigneeId());
        if(f.dueOn().isBefore(p.startOn())||f.dueOn().isAfter(p.dueOn()))throw err(HttpStatus.BAD_REQUEST,"Prazo fora do cronograma do projeto.");
    }
    @Transactional
    public UUID createTask(UUID actorId,UUID projectId,TaskFields f){
        Actor a=actor(actorId,true,true);Project p=project(a,projectId);writable(p);validateTask(p,f);
        UUID id=UUID.randomUUID();
        db.update("insert into mozart.ops_task(id,project_id,title,description,assignee_id,priority,due_on) values (?,?,?,?,?,?,?)",
            id,projectId,f.title().strip(),f.description().strip(),f.assigneeId(),f.priority(),f.dueOn());
        event(a,null,projectId,"TASK_CREATED",id,"Tarefa criada");return id;
    }
    @Transactional
    public void editTask(UUID actorId,UUID id,EditTask r){
        Actor a=actor(actorId,true,true);var ctx=task(a,id,false);writable(ctx.project());version(ctx.task().version(),r.version());
        if(ctx.task().status().equals("DONE"))throw err(HttpStatus.CONFLICT,"Reabra a tarefa antes de editar.");
        var f=r.fields();validateTask(ctx.project(),f);
        db.update("""
            update mozart.ops_task set title=?,description=?,assignee_id=?,priority=?,due_on=?,version=version+1,updated_at=now() where id=?
            """,f.title().strip(),f.description().strip(),f.assigneeId(),f.priority(),f.dueOn(),id);
        event(a,null,ctx.project().id(),"TASK_UPDATED",id,"Responsável: "+f.assigneeId()+"; prazo: "+f.dueOn());
    }
    @Transactional
    public void taskStatus(UUID actorId,UUID id,TaskStatus r){
        Actor a=actor(actorId,true,false);var ctx=task(a,id,true);writable(ctx.project());version(ctx.task().version(),r.version());
        if(!TASK_STATES.contains(r.status()))throw err(HttpStatus.BAD_REQUEST,"Status inválido.");
        if(!a.admin()&&(r.status().equals("DONE")||ctx.task().status().equals("DONE")))throw err(HttpStatus.FORBIDDEN,"Conclusão e reabertura restritas ao administrador.");
        if(r.status().equals("DONE")&&exists("""
            select exists(select 1 from mozart.ops_deliverable where task_id=? and status='PENDING')
            or coalesce((select status<>'APPROVED' from mozart.ops_deliverable where task_id=? order by created_at desc,id desc limit 1),false)
            """,id,id))throw err(HttpStatus.CONFLICT,"Revise as entregas pendentes e aprove a última versão antes de concluir.");
        db.update("update mozart.ops_task set status=?,version=version+1,updated_at=now() where id=?",r.status(),id);
        event(a,null,ctx.project().id(),"TASK_STATUS",id,"Status: "+ctx.task().status()+" → "+r.status());
    }
    public Page<Deliverable> deliverables(UUID actorId,UUID id,int page){
        Actor a=actor(actorId,false,false);task(a,id,false);
        return page(db.query("""
            select d.*,s.display_name as submitter_name,r.display_name as reviewer_name from mozart.ops_deliverable d
            join mozart.iam_account s on s.id=d.submitted_by left join mozart.iam_account r on r.id=d.reviewer_id
            where d.task_id=? order by d.created_at desc,d.id desc limit 51 offset ?
            """,(r,n)->new Deliverable(r.getObject("id",UUID.class),r.getObject("task_id",UUID.class),r.getString("title"),
            r.getString("artifact_url"),r.getObject("submitted_by",UUID.class),r.getString("submitter_name"),r.getString("status"),r.getString("review_note"),
            r.getString("reviewer_name"),r.getObject("created_at",OffsetDateTime.class),r.getObject("reviewed_at",OffsetDateTime.class)),id,page*50));
    }
    private String link(String value){
        try{URI uri=URI.create(value.strip());
            if(!"https".equals(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||uri.getRawFragment()!=null)throw new IllegalArgumentException();
            return uri.toASCIIString();}
        catch(IllegalArgumentException e){throw err(HttpStatus.BAD_REQUEST,"Use um link HTTPS válido, sem credenciais ou fragmento.");}
    }
    @Transactional
    public UUID submit(UUID actorId,UUID taskId,Submission r){
        Actor a=actor(actorId,true,false);var ctx=task(a,taskId,true);writable(ctx.project());
        if(ctx.task().status().equals("DONE"))throw err(HttpStatus.CONFLICT,"Tarefa concluída.");
        String url=link(r.artifactUrl());if(url.length()>1000)throw err(HttpStatus.BAD_REQUEST,"Link muito longo.");
        if(exists("select exists(select 1 from mozart.ops_deliverable where task_id=? and status='PENDING')",taskId))
            throw err(HttpStatus.CONFLICT,"Já existe uma versão aguardando revisão.");
        UUID id=UUID.randomUUID();
        db.update("insert into mozart.ops_deliverable(id,task_id,title,artifact_url,submitted_by) values (?,?,?,?,?)",id,taskId,r.title().strip(),url,a.id());
        db.update("update mozart.ops_task set status='REVIEW',version=version+1,updated_at=now() where id=?",taskId);
        event(a,null,ctx.project().id(),"DELIVERABLE_SUBMITTED",id,"Versão enviada para revisão");return id;
    }
    @Transactional
    public void review(UUID actorId,UUID id,Review r){
        Actor a=actor(actorId,true,true);
        UUID taskId=one(db.query("select task_id from mozart.ops_deliverable where id=?",(rs,n)->rs.getObject(1,UUID.class),id));
        var ctx=task(a,taskId,false);writable(ctx.project());
        if(!List.of("APPROVED","REJECTED").contains(r.status())||(r.status().equals("REJECTED")&&r.note().isBlank()))
            throw err(HttpStatus.BAD_REQUEST,"Informe decisão válida e motivo da rejeição.");
        int changed=db.update("update mozart.ops_deliverable set status=?,reviewer_id=?,review_note=?,reviewed_at=now() where id=? and status='PENDING'",
            r.status(),a.id(),r.note().strip(),id);
        if(changed!=1)throw err(HttpStatus.CONFLICT,"Entrega já revisada.");
        event(a,null,ctx.project().id(),"DELIVERABLE_REVIEWED",id,"Decisão: "+r.status());
    }
    private Page<Event> events(String scope,UUID id,int page){
        return page(db.query("select e.*,a.display_name as actor_name from mozart.ops_event e join mozart.iam_account a on a.id=e.actor_id where "+scope+"=? order by e.occurred_at desc,e.id desc limit 51 offset ?",
            (r,n)->new Event(r.getObject("id",UUID.class),r.getString("action"),r.getObject("subject_id",UUID.class),r.getString("detail"),
            r.getString("actor_name"),r.getObject("occurred_at",OffsetDateTime.class)),id,page*50));
    }
    public Page<Event> history(UUID actorId,UUID id,int page){project(actor(actorId,false,false),id);return events("e.project_id",id,page);}
    public Page<Event> customerHistory(UUID actorId,UUID id,int page){actor(actorId,false,true);customer(id);return events("e.customer_id",id,page);}
    public Metrics metrics(UUID actorId){
        Actor a=actor(actorId,false,false);
        return db.queryForObject("""
            with visible as (select p.id,p.status,p.due_on from mozart.ops_project p where
            """+SCOPE+"""
            ), tasks as (select t.id,t.status,t.due_on,p.status as project_status from mozart.ops_task t join visible p on p.id=t.project_id)
            select (select count(*) from visible) as projects,
              (select count(*) from visible where status='ACTIVE') as active_projects,
              (select count(*) from visible where status not in ('DONE','CANCELLED') and due_on<(now() at time zone 'America/Sao_Paulo')::date) as overdue_projects,
              (select count(*) from tasks) as tasks,
              (select count(*) from tasks where status='DONE') as completed_tasks,
              (select count(*) from tasks where status<>'DONE' and project_status not in ('DONE','CANCELLED') and due_on<(now() at time zone 'America/Sao_Paulo')::date) as overdue_tasks,
              (select count(*) from mozart.ops_deliverable d join tasks t on t.id=d.task_id where d.status='PENDING' and t.project_status not in ('DONE','CANCELLED')) as pending_deliverables
            """,(r,n)->new Metrics(r.getLong("projects"),r.getLong("active_projects"),r.getLong("overdue_projects"),r.getLong("tasks"),
            r.getLong("completed_tasks"),r.getLong("overdue_tasks"),r.getLong("pending_deliverables")),a.admin(),a.id(),a.id());
    }
}
