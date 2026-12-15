package br.com.mozarts.commercial;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static br.com.mozarts.commercial.CommercialController.*;

@Service
@Transactional(readOnly=true)
public class CommercialService {
    private final JdbcTemplate db;
    private static final BigDecimal MAX=new BigDecimal("999999999999.99");
    private static final String SELECT="""
        select p.*,m.status as mail_status from mozart.com_proposal p
        left join mozart.com_mail m on m.proposal_id=p.id
        """;
    public CommercialService(JdbcTemplate db){this.db=db;}
    public record Page<T>(List<T> items,boolean hasMore){}
    public record Catalog(UUID id,String title,String description,BigDecimal price,boolean active,long version){}
    public record Proposal(UUID id,UUID familyId,int revision,UUID customerId,UUID projectId,UUID leadId,
        String customerName,String customerEmail,String title,String terms,LocalDate validUntil,
        BigDecimal subtotal,BigDecimal discount,BigDecimal total,String status,String decisionNote,long version,String mailStatus,OffsetDateTime createdAt){}
    public record Line(UUID serviceId,String title,int quantity,BigDecimal unitPrice){}
    public record Detail(Proposal proposal,List<Line> items){}
    public record Contract(UUID id,UUID proposalId,UUID customerId,String title,String terms,BigDecimal amount,
        LocalDate startOn,LocalDate endOn,String status,String evidence,long version){}
    public record Event(UUID id,String action,String detail,String actorName,OffsetDateTime occurredAt){}
    private record Customer(String name,String email){}
    private static ResponseStatusException error(HttpStatus status,String message){return new ResponseStatusException(status,message);}
    private static LocalDate today(){return LocalDate.now(ZoneId.of("America/Sao_Paulo"));}
    private static <T> T one(List<T> rows){if(rows.isEmpty())throw error(HttpStatus.NOT_FOUND,"Registro não encontrado.");return rows.getFirst();}
    private static <T> Page<T> page(List<T> rows){return new Page<>(rows.size()>50?List.copyOf(rows.subList(0,50)):rows,rows.size()>50);}
    private boolean exists(String sql,Object... args){return Boolean.TRUE.equals(db.queryForObject(sql,Boolean.class,args));}
    private void admin(UUID actor,boolean write){
        if(write)db.query("select pg_advisory_xact_lock(62020001)",(r,n)->1);
        var rows=db.query("select role from mozart.iam_account where id=? and active"+(write?" for update":""),(r,n)->r.getString(1),actor);
        if(rows.isEmpty()||!rows.getFirst().equals("ADMIN"))throw error(HttpStatus.FORBIDDEN,"Acesso negado.");
    }
    private static void version(long current,long expected){if(current!=expected)throw error(HttpStatus.CONFLICT,"Registro alterado. Atualize a página.");}
    private static BigDecimal money(BigDecimal amount){
        try{if(amount.signum()<0||amount.compareTo(MAX)>0)throw new ArithmeticException();return amount.setScale(2,RoundingMode.UNNECESSARY);}
        catch(ArithmeticException e){throw error(HttpStatus.BAD_REQUEST,"Valor monetário inválido.");}
    }
    private static Catalog catalogRow(java.sql.ResultSet r)throws java.sql.SQLException{return new Catalog(r.getObject("id",UUID.class),r.getString("title"),r.getString("description"),r.getBigDecimal("price"),r.getBoolean("active"),r.getLong("version"));}
    public Page<Catalog> catalog(UUID actor,int p){admin(actor,false);return page(db.query("select * from mozart.com_service order by active desc,title,id limit 51 offset ?",(r,n)->catalogRow(r),p*50));}
    @Transactional public UUID createCatalog(UUID actor,CatalogFields f){admin(actor,true);UUID id=UUID.randomUUID();
        db.update("insert into mozart.com_service(id,title,description,price) values (?,?,?,?)",id,f.title().strip(),f.description().strip(),money(f.price()));return id;}
    @Transactional public void editCatalog(UUID actor,UUID id,CatalogEdit r){admin(actor,true);var f=r.fields();
        if(db.update("update mozart.com_service set title=?,description=?,price=?,active=?,version=version+1 where id=? and version=?",
            f.title().strip(),f.description().strip(),money(f.price()),r.active(),id,r.version())!=1)throw error(HttpStatus.CONFLICT,"Serviço alterado ou inexistente.");}
    private static Proposal proposalRow(java.sql.ResultSet r)throws java.sql.SQLException{
        return new Proposal(r.getObject("id",UUID.class),r.getObject("family_id",UUID.class),r.getInt("revision"),r.getObject("customer_id",UUID.class),
            r.getObject("project_id",UUID.class),r.getObject("lead_id",UUID.class),r.getString("customer_name"),r.getString("customer_email"),
            r.getString("title"),r.getString("terms"),r.getObject("valid_until",LocalDate.class),r.getBigDecimal("subtotal"),r.getBigDecimal("discount"),
            r.getBigDecimal("total"),r.getString("status"),r.getString("decision_note"),r.getLong("version"),r.getString("mail_status"),r.getObject("created_at",OffsetDateTime.class));
    }
    private Proposal proposal(UUID id){return one(db.query(SELECT+" where p.id=?",(r,n)->proposalRow(r),id));}
    private Detail detail(UUID id){return new Detail(proposal(id),db.query("""
        select service_id,title,quantity,unit_price from mozart.com_proposal_item where proposal_id=? order by position
        """,(r,n)->new Line(r.getObject(1,UUID.class),r.getString(2),r.getInt(3),r.getBigDecimal(4)),id));}
    public Detail detail(UUID actor,UUID id){admin(actor,false);return detail(id);}
    public Page<Proposal> proposals(UUID actor,int p){admin(actor,false);return page(db.query(SELECT+" order by p.created_at desc,p.id desc limit 51 offset ?",(r,n)->proposalRow(r),p*50));}
    private void event(UUID actor,UUID id,String action,String detail){db.update("insert into mozart.com_event(id,proposal_id,actor_id,action,detail) values (?,?,?,?,?)",UUID.randomUUID(),id,actor,action,detail);}
    private void noPendingMail(Proposal p){if("RESERVED".equals(p.mailStatus()))throw error(HttpStatus.CONFLICT,"Envio reservado/em andamento; confirme a situação antes de alterar.");}
    private UUID insert(UUID actor,UUID family,int revision,ProposalFields f){
        if(f.validUntil().isBefore(today()))throw error(HttpStatus.BAD_REQUEST,"Validade anterior à data atual.");
        Customer customer=one(db.query("select display_name,email from mozart.crm_customer where id=?",(r,n)->new Customer(r.getString(1),r.getString(2)),f.customerId()));
        if(f.projectId()!=null&&!exists("select exists(select 1 from mozart.ops_project where id=? and customer_id=?)",f.projectId(),f.customerId()))
            throw error(HttpStatus.BAD_REQUEST,"Projeto não pertence ao cliente.");
        if(f.leadId()!=null&&!exists("select exists(select 1 from mozart.crm_lead where id=? and customer_id=? and stage='WON')",f.leadId(),f.customerId()))
            throw error(HttpStatus.BAD_REQUEST,"Oportunidade não pertence ao cliente.");
        List<Line> lines=new ArrayList<>();BigDecimal subtotal=BigDecimal.ZERO;
        for(Item item:f.items()){
            Catalog c=one(db.query("select * from mozart.com_service where id=? and active",(r,n)->catalogRow(r),item.serviceId()));
            BigDecimal unit=money(item.unitPrice());subtotal=subtotal.add(unit.multiply(BigDecimal.valueOf(item.quantity())));
            lines.add(new Line(c.id(),c.title(),item.quantity(),unit));
        }
        subtotal=money(subtotal);BigDecimal discount=money(f.discount());
        if(subtotal.signum()<=0||discount.compareTo(subtotal)>=0)throw error(HttpStatus.BAD_REQUEST,"Total deve ser positivo e desconto menor que subtotal.");
        UUID id=UUID.randomUUID();
        db.update("""
            insert into mozart.com_proposal(id,family_id,revision,customer_id,project_id,lead_id,customer_name,customer_email,title,terms,valid_until,subtotal,discount,created_by)
            values (?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """,id,family,revision,f.customerId(),f.projectId(),f.leadId(),customer.name(),customer.email(),f.title().strip(),f.terms().strip(),f.validUntil(),subtotal,discount,actor);
        int position=1;for(Line line:lines)db.update("insert into mozart.com_proposal_item(proposal_id,position,service_id,title,quantity,unit_price) values (?,?,?,?,?,?)",
            id,position++,line.serviceId(),line.title(),line.quantity(),line.unitPrice());
        event(actor,id,"CREATED","Revisão "+revision);return id;
    }
    @Transactional public UUID create(UUID actor,ProposalFields f){admin(actor,true);return insert(actor,UUID.randomUUID(),1,f);}
    @Transactional public UUID revise(UUID actor,UUID id,Revision r){
        admin(actor,true);Proposal p=proposal(id);version(p.version(),r.version());noPendingMail(p);
        if(!List.of("DRAFT","ISSUED","REJECTED").contains(p.status())||!p.customerId().equals(r.fields().customerId()))
            throw error(HttpStatus.CONFLICT,"Não é possível revisar esta proposta ou alterar seu cliente.");
        db.update("update mozart.com_proposal set status='SUPERSEDED',version=version+1 where id=?",id);
        UUID next=insert(actor,p.familyId(),p.revision()+1,r.fields());
        event(actor,id,"SUPERSEDED","Nova revisão: "+next);return next;
    }
    @Transactional public void decision(UUID actor,UUID id,Decision r){
        admin(actor,true);Proposal p=proposal(id);version(p.version(),r.version());noPendingMail(p);
        boolean allowed=switch(r.status()){
            case "ISSUED" -> p.status().equals("DRAFT")&&!p.validUntil().isBefore(today());
            case "ACCEPTED" -> p.status().equals("ISSUED")&&!p.validUntil().isBefore(today())&&!r.note().isBlank();
            case "REJECTED" -> p.status().equals("ISSUED")&&!r.note().isBlank();
            case "VOID" -> List.of("DRAFT","ISSUED","REJECTED").contains(p.status())&&!r.note().isBlank();
            default -> false;};
        if(!allowed)throw error(HttpStatus.CONFLICT,"Transição inválida, proposta vencida ou evidência ausente.");
        db.update("update mozart.com_proposal set status=?,decision_note=?,version=version+1 where id=?",r.status(),r.note().strip(),id);
        event(actor,id,r.status(),r.note().strip());
    }
    @Transactional public Detail reserveMail(UUID actor,UUID id,long expected){
        admin(actor,true);Proposal p=proposal(id);version(p.version(),expected);
        if(!p.status().equals("ISSUED")||p.validUntil().isBefore(today())||p.mailStatus()!=null)
            throw error(HttpStatus.CONFLICT,"Somente proposta emitida, válida e sem tentativa anterior pode ser enviada.");
        db.update("insert into mozart.com_mail(proposal_id,status) values (?,'RESERVED')",id);event(actor,id,"MAIL_RESERVED","Envio solicitado");
        return detail(id);
    }
    @Transactional public void finishMail(UUID actor,UUID id,boolean ok){
        // Completion is internal and must persist even if the actor's account was disabled during SMTP.
        if(db.update("update mozart.com_mail set status=?,finished_at=now() where proposal_id=? and status='RESERVED'",ok?"SUBMITTED":"UNCERTAIN",id)!=1)
            throw error(HttpStatus.CONFLICT,"Estado de envio inesperado.");
        event(actor,id,ok?"MAIL_SUBMITTED":"MAIL_UNCERTAIN",ok?"Envio realizado; recebimento ainda não confirmado":"Não foi possível confirmar o envio; verifique antes de reenviar");
    }
    public Page<Event> history(UUID actor,UUID id,int p){admin(actor,false);proposal(id);return page(db.query("""
        select e.*,coalesce(a.display_name,'Cliente (aceite online)') as display_name from mozart.com_event e left join mozart.iam_account a on a.id=e.actor_id where e.proposal_id=? order by e.occurred_at desc,e.id desc limit 51 offset ?
        """,(r,n)->new Event(r.getObject("id",UUID.class),r.getString("action"),r.getString("detail"),r.getString("display_name"),r.getObject("occurred_at",OffsetDateTime.class)),id,p*50));}
    private static Contract contractRow(java.sql.ResultSet r)throws java.sql.SQLException{
        return new Contract(r.getObject("id",UUID.class),r.getObject("proposal_id",UUID.class),r.getObject("customer_id",UUID.class),
            r.getString("title"),r.getString("terms"),r.getBigDecimal("amount"),r.getObject("start_on",LocalDate.class),r.getObject("end_on",LocalDate.class),
            r.getString("status"),r.getString("evidence"),r.getLong("version"));}
    public Page<Contract> contracts(UUID actor,int p){admin(actor,false);return page(db.query("select * from mozart.com_contract order by created_at desc,id desc limit 51 offset ?",(r,n)->contractRow(r),p*50));}
    private void checkContractProposal(Proposal p,LocalDate start,LocalDate end){
        if(end.isBefore(start)||start.getYear()<1900||end.getYear()>9999)
            throw error(HttpStatus.BAD_REQUEST,"Informe um período de vigência válido.");
        if(!p.status().equals("ACCEPTED")||exists("select exists(select 1 from mozart.com_contract where proposal_id=?)",p.id()))
            throw error(HttpStatus.CONFLICT,"A proposta deve estar aceita e ainda não possuir contrato.");
    }
    public ContractDraftGenerator.Draft contractDraft(UUID actor,UUID id,DraftDates dates){
        admin(actor,false);Detail d=detail(id);
        checkContractProposal(d.proposal(),dates.startOn(),dates.endOn());
        return ContractDraftGenerator.generate(d,dates.startOn(),dates.endOn());
    }
    @Transactional public UUID generatedContract(UUID actor,GeneratedContractFields f){
        admin(actor,true);Detail d=detail(f.proposalId());
        checkContractProposal(d.proposal(),f.startOn(),f.endOn());
        var draft=ContractDraftGenerator.generate(d,f.startOn(),f.endOn());
        String terms=ContractDraftGenerator.combine(draft,f.clauses());
        return persistContract(actor,d.proposal(),f.title(),terms,f.startOn(),f.endOn());
    }
    @Transactional public UUID contract(UUID actor,ContractFields f){
        admin(actor,true);Proposal p=proposal(f.proposalId());
        if(!p.status().equals("ACCEPTED")||f.endOn().isBefore(f.startOn())||exists("select exists(select 1 from mozart.com_contract where proposal_id=?)",p.id()))
            throw error(HttpStatus.CONFLICT,"Exige proposta aceita, datas válidas e ausência de contrato anterior.");
        return persistContract(actor,p,f.title(),f.terms(),f.startOn(),f.endOn());
    }
    private UUID persistContract(UUID actor,Proposal p,String title,String terms,LocalDate start,LocalDate end){
        UUID id=UUID.randomUUID();
        db.update("insert into mozart.com_contract(id,proposal_id,customer_id,title,terms,amount,start_on,end_on) values (?,?,?,?,?,?,?,?)",
            id,p.id(),p.customerId(),title.strip(),terms.strip(),p.total(),start,end);
        event(actor,p.id(),"CONTRACT_CREATED","Contrato "+id);return id;
    }
    @Transactional public void contractState(UUID actor,UUID id,ContractState f){
        admin(actor,true);Contract c=one(db.query("select * from mozart.com_contract where id=?",(r,n)->contractRow(r),id));version(c.version(),f.version());
        boolean allowed=switch(f.status()){
            case "ACTIVE" -> c.status().equals("DRAFT")&&!c.endOn().isBefore(today());
            case "ENDED" -> c.status().equals("ACTIVE");
            case "CANCELLED" -> List.of("DRAFT","ACTIVE").contains(c.status());
            default -> false;};
        if(!allowed||f.evidence().isBlank())throw error(HttpStatus.CONFLICT,"Transição inválida ou evidência ausente.");
        if(f.status().equals("CANCELLED")&&exists("select exists(select 1 from mozart.fin_entry where contract_id=? and state='OPEN')",id))throw error(HttpStatus.CONFLICT,"Resolva as parcelas em aberto no Financeiro antes de cancelar o contrato.");
        db.update("update mozart.com_contract set status=?,evidence=?,version=version+1 where id=?",f.status(),f.evidence().strip(),id);
        event(actor,c.proposalId(),"CONTRACT_"+f.status(),f.evidence().strip());
    }
}
