package br.com.mozarts.finance;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static br.com.mozarts.finance.FinanceController.*;

@Service
@Transactional(readOnly=true)
public class FinanceService {
 private final JdbcTemplate db;
 private static final UUID CONTRACT_CATEGORY=UUID.fromString("00000000-0000-0000-0000-000000002101");
 private static final List<String> METHODS=List.of("PIX","TRANSFER","CARD","CASH","BOLETO","OTHER");
 public FinanceService(JdbcTemplate db){this.db=db;}
 public record Page<T>(List<T> items,boolean hasMore){}
 public record Category(UUID id,String direction,String title){}
 public record Contract(UUID id,String title,String customerName,BigDecimal amount,LocalDate startOn,LocalDate endOn,boolean scheduled){}
 public record Entry(UUID id,String direction,UUID categoryId,String categoryName,String title,BigDecimal amount,LocalDate dueOn,UUID customerId,String customerName,UUID projectId,String projectName,UUID contractId,Integer installment,String state,long version){}
 public record Summary(BigDecimal received,BigDecimal paid,BigDecimal net,BigDecimal openingNet,BigDecimal closingNet,BigDecimal receivable,BigDecimal payable,BigDecimal overdueReceivable,BigDecimal overduePayable){}
 public record ResultLine(UUID id,String name,BigDecimal received,BigDecimal paid,BigDecimal net){}
 public record Day(LocalDate date,BigDecimal received,BigDecimal paid,BigDecimal net){}
 public record Event(UUID id,String action,String detail,String actorName,OffsetDateTime createdAt){}
 private record Movement(UUID id,BigDecimal amount,LocalDate occurredOn,String method){}
 private record ContractData(UUID id,UUID customerId,UUID projectId,String title,BigDecimal amount,String status){}
 private static LocalDate today(){return LocalDate.now(ZoneId.of("America/Sao_Paulo"));}
 private static ResponseStatusException error(HttpStatus status,String message){return new ResponseStatusException(status,message);}
 private static <T> T one(List<T> rows){if(rows.isEmpty())throw error(HttpStatus.NOT_FOUND,"Registro não encontrado.");return rows.getFirst();}
 private static <T> Page<T> page(List<T> rows){return new Page<>(rows.size()>50?List.copyOf(rows.subList(0,50)):rows,rows.size()>50);}
 private boolean exists(String sql,Object...args){return Boolean.TRUE.equals(db.queryForObject(sql,Boolean.class,args));}
 private void admin(UUID actor,boolean write){
  // Shared with M20 to serialize contract state and financial scheduling.
  if(write)db.query("select pg_advisory_xact_lock(62020001)",(r,n)->1);
  if(!exists("select exists(select 1 from mozart.iam_account where id=? and active and role='ADMIN')",actor))
   throw error(HttpStatus.FORBIDDEN,"Acesso negado.");
  if(write&&db.query("select id from mozart.iam_account where id=? and active and role='ADMIN' for update",(r,n)->r.getObject(1,UUID.class),actor).isEmpty())
   throw error(HttpStatus.FORBIDDEN,"Acesso negado.");
 }
 private void direction(String s){if(!List.of("IN","OUT").contains(s))throw error(HttpStatus.BAD_REQUEST,"Tipo de lançamento inválido.");}
 private void dates(LocalDate from,LocalDate to){if(to.isBefore(from)||ChronoUnit.DAYS.between(from,to)>366)throw error(HttpStatus.BAD_REQUEST,"Escolha um período de até 367 dias.");}
 private void occurred(LocalDate date){if(date.isAfter(today()))throw error(HttpStatus.BAD_REQUEST,"A movimentação não pode ter data futura.");}
 public List<Category> categories(UUID actor){admin(actor,false);return db.query("select * from mozart.fin_category order by direction,title",(r,n)->new Category(r.getObject("id",UUID.class),r.getString("direction"),r.getString("title")));}
 @Transactional public UUID category(UUID actor,CategoryFields f){
  admin(actor,true);direction(f.direction());
  if(exists("select exists(select 1 from mozart.fin_category where direction=? and lower(title)=lower(?))",f.direction(),f.title().strip()))throw error(HttpStatus.CONFLICT,"Categoria já cadastrada.");
  if(db.queryForObject("select count(*) from mozart.fin_category",Long.class)>=500)throw error(HttpStatus.CONFLICT,"Limite de categorias atingido.");
  UUID id=UUID.randomUUID();db.update("insert into mozart.fin_category(id,direction,title) values (?,?,?)",id,f.direction(),f.title().strip());return id;
 }
 private static final String ENTRY_SELECT="""
  select e.*,c.title as category_name,u.display_name as customer_name,p.title as project_name
  from mozart.fin_entry e join mozart.fin_category c on c.id=e.category_id
  left join mozart.crm_customer u on u.id=e.customer_id left join mozart.ops_project p on p.id=e.project_id
  """;
 private static Entry row(java.sql.ResultSet r)throws java.sql.SQLException{
  return new Entry(r.getObject("id",UUID.class),r.getString("direction"),r.getObject("category_id",UUID.class),r.getString("category_name"),r.getString("title"),r.getBigDecimal("amount"),r.getObject("due_on",LocalDate.class),r.getObject("customer_id",UUID.class),r.getString("customer_name"),r.getObject("project_id",UUID.class),r.getString("project_name"),r.getObject("contract_id",UUID.class),r.getObject("installment",Integer.class),r.getString("state"),r.getLong("version"));
 }
 private Entry entry(UUID id){return one(db.query(ENTRY_SELECT+" where e.id=?",(r,n)->row(r),id));}
 public Page<Entry> entries(UUID actor,String direction,String state,int p){
  admin(actor,false);if(!direction.isEmpty())direction(direction);
  if(!List.of("","OPEN","SETTLED","CANCELLED","OVERDUE").contains(state))throw error(HttpStatus.BAD_REQUEST,"Situação inválida.");
  return page(db.query(ENTRY_SELECT+" where (?='' or e.direction=?) and (?='' or e.state=? or (?='OVERDUE' and e.state='OPEN' and e.due_on<?)) order by e.due_on,e.id limit 51 offset ?",(r,n)->row(r),direction,direction,state,state,state,today(),p*50));
 }
 private void event(UUID actor,UUID id,String action,String detail){db.update("insert into mozart.fin_event(id,entry_id,actor_id,action,detail) values (?,?,?,?,?)",UUID.randomUUID(),id,actor,action,detail);}
 private UUID insert(UUID actor,UUID request,String direction,UUID category,String title,BigDecimal amount,LocalDate due,UUID customer,UUID project,UUID contract,Integer installment){
  UUID id=UUID.randomUUID();
  db.update("""
   insert into mozart.fin_entry(id,request_id,created_by,direction,category_id,title,amount,due_on,customer_id,project_id,contract_id,installment)
   values (?,?,?,?,?,?,?,?,?,?,?,?)
   """,id,request,actor,direction,category,title,amount,due,customer,project,contract,installment);
  event(actor,id,"CREATED",contract==null?"Lançamento manual":"Parcela contratual "+installment);return id;
 }
 @Transactional public UUID create(UUID actor,EntryFields f){
  admin(actor,true);direction(f.direction());
  var previous=db.query("select id from mozart.fin_entry where created_by=? and request_id=?",(r,n)->r.getObject(1,UUID.class),actor,f.requestId());
  if(!previous.isEmpty()){
   Entry old=entry(previous.getFirst());
   if(old.contractId()!=null||!old.direction().equals(f.direction())||!old.categoryId().equals(f.categoryId())||!old.title().equals(f.title().strip())||old.amount().compareTo(f.amount())!=0||!old.dueOn().equals(f.dueOn())||!Objects.equals(old.customerId(),f.customerId())||!Objects.equals(old.projectId(),f.projectId()))
    throw error(HttpStatus.CONFLICT,"Solicitação já utilizada com outros dados.");
   return old.id();
  }
  if(!exists("select exists(select 1 from mozart.fin_category where id=? and direction=?)",f.categoryId(),f.direction()))throw error(HttpStatus.BAD_REQUEST,"Categoria incompatível.");
  if(f.customerId()!=null&&!exists("select exists(select 1 from mozart.crm_customer where id=?)",f.customerId()))throw error(HttpStatus.BAD_REQUEST,"Cliente não encontrado.");
  if(f.projectId()!=null&&(f.customerId()==null||!exists("select exists(select 1 from mozart.ops_project where id=? and customer_id=?)",f.projectId(),f.customerId())))throw error(HttpStatus.BAD_REQUEST,"Projeto não pertence ao cliente.");
  return insert(actor,f.requestId(),f.direction(),f.categoryId(),f.title().strip(),f.amount(),f.dueOn(),f.customerId(),f.projectId(),null,null);
 }
 public Page<Contract> contracts(UUID actor,int p){admin(actor,false);return page(db.query("""
  select c.id,c.title,u.display_name,c.amount,c.start_on,c.end_on,(s.contract_id is not null) as scheduled
  from mozart.com_contract c join mozart.crm_customer u on u.id=c.customer_id left join mozart.fin_schedule s on s.contract_id=c.id
  where c.status='ACTIVE' order by c.created_at desc,c.id limit 51 offset ?
  """,(r,n)->new Contract(r.getObject(1,UUID.class),r.getString(2),r.getString(3),r.getBigDecimal(4),r.getObject(5,LocalDate.class),r.getObject(6,LocalDate.class),r.getBoolean(7)),p*50));}
 @Transactional public void schedule(UUID actor,UUID id,Schedule f){
  admin(actor,true);
  var c=one(db.query("""
   select c.id,c.customer_id,p.project_id,c.title,c.amount,c.status from mozart.com_contract c join mozart.com_proposal p on p.id=c.proposal_id where c.id=?
   """,(r,n)->new ContractData(r.getObject(1,UUID.class),r.getObject(2,UUID.class),r.getObject(3,UUID.class),r.getString(4),r.getBigDecimal(5),r.getString(6)),id));
  if(!c.status().equals("ACTIVE"))throw error(HttpStatus.CONFLICT,"Ative o contrato antes de gerar as parcelas.");
  if(exists("select exists(select 1 from mozart.fin_schedule where contract_id=?)",id)){
   if(exists("select exists(select 1 from mozart.fin_schedule where contract_id=? and installments=? and first_due=?)",id,f.installments(),f.firstDue()))return;
   throw error(HttpStatus.CONFLICT,"Este contrato já possui um parcelamento.");
  }
  BigInteger cents=c.amount().movePointRight(2).toBigIntegerExact();
  var split=cents.divideAndRemainder(BigInteger.valueOf(f.installments()));
  if(split[0].signum()==0)throw error(HttpStatus.BAD_REQUEST,"Quantidade de parcelas incompatível com o valor.");
  db.update("insert into mozart.fin_schedule(contract_id,installments,first_due,amount,created_by) values (?,?,?,?,?)",id,f.installments(),f.firstDue(),c.amount(),actor);
  for(int i=0;i<f.installments();i++){
   BigDecimal amount=new BigDecimal(split[0].add(i<split[1].intValueExact()?BigInteger.ONE:BigInteger.ZERO),2);
   insert(actor,UUID.randomUUID(),"IN",CONTRACT_CATEGORY,c.title()+" · "+(i+1)+"/"+f.installments(),amount,f.firstDue().plusMonths(i),c.customerId(),c.projectId(),id,i+1);
  }
 }
 private void check(Entry e,long version,String state){if(e.version()!=version||!e.state().equals(state))throw error(HttpStatus.CONFLICT,"Lançamento atualizado ou operação indisponível. Atualize a página.");}
 private void change(Entry e,String state){db.update("update mozart.fin_entry set state=?,version=version+1 where id=?",state,e.id());}
 @Transactional public void settle(UUID actor,UUID id,Settle f){
  admin(actor,true);Entry e=entry(id);check(e,f.version(),"OPEN");occurred(f.occurredOn());
  if(!METHODS.contains(f.method()))throw error(HttpStatus.BAD_REQUEST,"Forma de pagamento inválida.");
  if(e.contractId()!=null&&exists("select exists(select 1 from mozart.com_contract where id=? and status='CANCELLED')",e.contractId()))throw error(HttpStatus.CONFLICT,"Contrato cancelado.");
  db.update("insert into mozart.fin_movement(id,entry_id,actor_id,kind,amount,occurred_on,method,reference) values (?,?,?,'SETTLE',?,?,?,?)",UUID.randomUUID(),id,actor,e.amount(),f.occurredOn(),f.method(),f.reference().strip());
  change(e,"SETTLED");event(actor,id,"SETTLED","Pagamento registrado em "+f.occurredOn()+" · "+f.reference().strip());
 }
 @Transactional public void reverse(UUID actor,UUID id,Reverse f){
  admin(actor,true);Entry e=entry(id);check(e,f.version(),"SETTLED");occurred(f.occurredOn());
  var m=one(db.query("""
   select m.id,m.amount,m.occurred_on,m.method from mozart.fin_movement m where m.entry_id=? and m.kind='SETTLE'
   and not exists(select 1 from mozart.fin_movement r where r.reverses_id=m.id)
   """,(r,n)->new Movement(r.getObject(1,UUID.class),r.getBigDecimal(2),r.getObject(3,LocalDate.class),r.getString(4)),id));
  if(f.occurredOn().isBefore(m.occurredOn()))throw error(HttpStatus.BAD_REQUEST,"Data anterior ao pagamento original.");
  db.update("insert into mozart.fin_movement(id,entry_id,actor_id,kind,amount,occurred_on,method,reference,reverses_id) values (?,?,?,'REVERSE',?,?,?,?,?)",UUID.randomUUID(),id,actor,m.amount(),f.occurredOn(),m.method(),f.reason().strip(),m.id());
  change(e,"OPEN");event(actor,id,"REVERSED","Estorno registrado em "+f.occurredOn()+" · "+f.reason().strip());
 }
 @Transactional public void cancel(UUID actor,UUID id,Cancel f){
  admin(actor,true);Entry e=entry(id);check(e,f.version(),"OPEN");change(e,"CANCELLED");event(actor,id,"CANCELLED",f.reason().strip());
 }
 public Page<Event> history(UUID actor,UUID id,int p){admin(actor,false);entry(id);return page(db.query("""
  select e.*,a.display_name from mozart.fin_event e join mozart.iam_account a on a.id=e.actor_id
  where e.entry_id=? order by e.created_at desc,e.id desc limit 51 offset ?
  """,(r,n)->new Event(r.getObject("id",UUID.class),r.getString("action"),r.getString("detail"),r.getString("display_name"),r.getObject("created_at",OffsetDateTime.class)),id,p*50));}
 private static final String CASH="""
  select m.occurred_on,e.direction,case when m.kind='SETTLE' then m.amount else -m.amount end as amount
  from mozart.fin_movement m join mozart.fin_entry e on e.id=m.entry_id
  """;
 public Summary summary(UUID actor,LocalDate from,LocalDate to){
  admin(actor,false);dates(from,to);
  return db.queryForObject("""
   with moves as (
   """+CASH+"""
   ), period as (
    select coalesce(sum(amount) filter(where direction='IN' and occurred_on between ? and ?),0) received,
     coalesce(sum(amount) filter(where direction='OUT' and occurred_on between ? and ?),0) paid,
     coalesce(sum(case when direction='IN' then amount else -amount end) filter(where occurred_on<?),0) opening
    from moves
   ), pending as (
    select coalesce(sum(amount) filter(where direction='IN'),0) receivable,
     coalesce(sum(amount) filter(where direction='OUT'),0) payable,
     coalesce(sum(amount) filter(where direction='IN' and due_on<?),0) overdue_in,
     coalesce(sum(amount) filter(where direction='OUT' and due_on<?),0) overdue_out
    from mozart.fin_entry where state='OPEN'
   )
   select period.*,pending.* from period cross join pending
   """,(r,n)->{BigDecimal in=r.getBigDecimal("received"),out=r.getBigDecimal("paid"),opening=r.getBigDecimal("opening"),net=in.subtract(out);
   return new Summary(in,out,net,opening,opening.add(net),r.getBigDecimal("receivable"),r.getBigDecimal("payable"),r.getBigDecimal("overdue_in"),r.getBigDecimal("overdue_out"));},from,to,from,to,from,today(),today());
 }
 public List<Day> cash(UUID actor,LocalDate from,LocalDate to){
  admin(actor,false);dates(from,to);
  return db.query("with moves as ("+CASH+") select occurred_on,coalesce(sum(amount) filter(where direction='IN'),0) received,coalesce(sum(amount) filter(where direction='OUT'),0) paid from moves where occurred_on between ? and ? group by occurred_on order by occurred_on",
    (r,n)->new Day(r.getObject(1,LocalDate.class),r.getBigDecimal(2),r.getBigDecimal(3),r.getBigDecimal(2).subtract(r.getBigDecimal(3))),from,to);
 }

 public Page<ResultLine> results(UUID actor,String group,LocalDate from,LocalDate to,int page){
  admin(actor,false);dates(from,to);
  String dimension=switch(group){
   case "customer" -> "e.customer_id";
   case "project" -> "e.project_id";
   default -> throw error(HttpStatus.BAD_REQUEST,"Agrupamento inválido.");
  };
  String name=group.equals("customer")?"u.display_name":"p.title";
  return page(db.query("""
   with totals as (
    select
   """+dimension+" as group_id,coalesce("+name+",'Sem vínculo') as name,"+"""
    coalesce(sum(case when m.kind='SETTLE' then m.amount else -m.amount end) filter(where e.direction='IN'),0) received,
    coalesce(sum(case when m.kind='SETTLE' then m.amount else -m.amount end) filter(where e.direction='OUT'),0) paid
    from mozart.fin_movement m join mozart.fin_entry e on e.id=m.entry_id
    left join mozart.crm_customer u on u.id=e.customer_id left join mozart.ops_project p on p.id=e.project_id
    where m.occurred_on between ? and ?
    group by 1,2
   ) select * from totals order by name,group_id nulls last limit 51 offset ?
   """,(r,n)->new ResultLine(r.getObject("group_id",UUID.class),r.getString("name"),r.getBigDecimal("received"),r.getBigDecimal("paid"),r.getBigDecimal("received").subtract(r.getBigDecimal("paid"))),from,to,page*50));
 }
}
