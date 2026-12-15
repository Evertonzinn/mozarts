import { useEffect, useState, type FormEvent, type ReactNode } from 'react';
import { api, message, type Account, type Page } from '../api';
import './operations.css';

type Customer={id:string;email:string;displayName:string;company:string;kind:string;legalName:string;document:string|null;phone:string;address:string;city:string;state:string;postalCode:string;version:number;createdAt:string};
type Project={id:string;customerId:string;customerName:string;title:string;description:string;ownerId:string;ownerName:string;status:string;priority:string;startOn:string;dueOn:string;version:number};
type Task={id:string;projectId:string;title:string;description:string;assigneeId:string;assigneeName:string;priority:string;status:string;dueOn:string;version:number};
type Deliverable={id:string;taskId:string;title:string;artifactUrl:string;submittedBy:string;submitterName:string;status:string;reviewNote:string;reviewerName:string|null;createdAt:string;reviewedAt:string|null};
type Event={id:string;action:string;subjectId:string;detail:string;actorName:string;occurredAt:string};
type Owner={id:string;displayName:string};
type Metrics={projects:number;activeProjects:number;overdueProjects:number;tasks:number;completedTasks:number;overdueTasks:number;pendingDeliverables:number};
const projectStates=[['PLANNED','Planejado'],['ACTIVE','Em execução'],['PAUSED','Pausado'],['DONE','Concluído'],['CANCELLED','Cancelado']];
const taskStates=[['TODO','A fazer'],['DOING','Em execução'],['REVIEW','Em revisão'],['DONE','Concluída']];
const priorities=[['LOW','Baixa'],['NORMAL','Normal'],['HIGH','Alta'],['URGENT','Urgente']];
const deliveryStates=[['PENDING','Aguardando revisão'],['APPROVED','Aprovada'],['REJECTED','Rejeitada']];
const label=(items:string[][],v:string)=>items.find(([k])=>k===v)?.[1]??v;
const date=(s:string)=>s.split('-').reverse().join('/');
const time=(s:string)=>new Date(s).toLocaleString('pt-BR');
const today=()=>new Date().toLocaleDateString('sv-SE',{timeZone:'America/Sao_Paulo'});
const closed=(p:Project)=>['DONE','CANCELLED'].includes(p.status);
const eventLabels:Record<string,string>={CUSTOMER_CREATED:'Cliente cadastrado',CUSTOMER_UPDATED:'Cadastro atualizado',PROJECT_CREATED:'Projeto criado',PROJECT_UPDATED:'Projeto atualizado',TASK_CREATED:'Tarefa criada',TASK_UPDATED:'Tarefa atualizada',TASK_STATUS:'Andamento alterado',DELIVERABLE_SUBMITTED:'Entrega enviada',DELIVERABLE_REVIEWED:'Entrega revisada'};
function useData<T>(path:string|null,rev:number){
 const key=(path??'')+'|'+rev;
 const [state,setState]=useState<{key:string;data:T|null;error:string;loading:boolean}>({key:'',data:null,error:'',loading:!!path});
 useEffect(()=>{let live=true;if(path)api<T>(path).then(data=>{if(live)setState({key,data,error:'',loading:false})}).catch(e=>{if(live)setState({key,data:null,error:message(e),loading:false})});return()=>{live=false}},[path,key]);
 return state.key===key?state:{key,data:null,error:'',loading:!!path};
}
function State({state}:{state:{loading:boolean;error:string}}){return <>{state.loading&&<p className="muted" role="status">Carregando…</p>}{state.error&&<p className="error" role="alert">{state.error}</p>}</>}
function Pager({page,more,setPage}:{page:number;more:boolean;setPage:(p:number)=>void}){return <div className="pagination"><button className="secondary" disabled={page===0} onClick={()=>setPage(page-1)}>Anterior</button><span>Página {page+1}</span><button className="secondary" disabled={!more} onClick={()=>setPage(page+1)}>Próxima</button></div>}
function Options({items}:{items:string[][]}){return <>{items.map(([k,v])=><option key={k} value={k}>{v}</option>)}</>}
function useMutation(){
 const [busy,setBusy]=useState(false),[error,setError]=useState('');
 async function run(action:()=>Promise<void>){if(busy)return;setBusy(true);setError('');try{await action()}catch(e){setError(message(e))}finally{setBusy(false)}}
 return {busy,error,run};
}
function FormShell({children,action,onCancel,caption='Salvar'}:{children:ReactNode;action:(d:FormData)=>Promise<void>;onCancel?:()=>void;caption?:string}){
 const m=useMutation();
 function submit(e:FormEvent<HTMLFormElement>){e.preventDefault();const data=new FormData(e.currentTarget);void m.run(()=>action(data))}
 return <form onSubmit={submit} className="ops-form"><fieldset disabled={m.busy}>{children}</fieldset>{m.error&&<p className="error" role="alert">{m.error}</p>}<div className="actions"><button className="primary" disabled={m.busy}>{m.busy?'Salvando…':caption}</button>{onCancel&&<button type="button" className="secondary" disabled={m.busy} onClick={onCancel}>Cancelar</button>}</div></form>
}
const str=(d:FormData,k:string)=>String(d.get(k)??'');
function History({path,rev}:{path:string;rev:number}){
 const [page,setPage]=useState(0);const r=useData<Page<Event>>(path+'?page='+page,rev);
 return <section className="ops-history"><h3>Histórico de atividades</h3><State state={r}/>{r.data?.items.length===0&&<p className="muted">Nenhum evento registrado neste módulo.</p>}{r.data?.items.map(e=><article key={e.id}><small>{time(e.occurredAt)} · {e.actorName}</small><strong>{eventLabels[e.action]??e.action}</strong><p>{e.detail}</p></article>)}<Pager page={page} more={!!r.data?.hasMore} setPage={setPage}/></section>
}
export function Operations({account,canManage,canClients,canReview}:{account:Account;canManage:boolean;canClients:boolean;canReview:boolean}){
 const [tab,setTab]=useState<'clients'|'projects'>('projects'),[rev,setRev]=useState(0),[projectId,setProjectId]=useState<string|null>(null),[newProjectCustomer,setNewProjectCustomer]=useState<Customer|null>(null);
 const metrics=useData<Metrics>('/ops/metrics',rev),owners=useData<Owner[]>(canManage?'/ops/owners':null,rev);
 const refresh=()=>setRev(v=>v+1);
 function openProject(id:string){setNewProjectCustomer(null);setProjectId(id);setTab('projects');refresh()}
 function newProject(c:Customer){setNewProjectCustomer(c);setTab('projects');setProjectId(null)}
 const m=metrics.data;
 return <div className="ops"><div className="ws-heading"><div><p className="kicker">MOZART / OPERAÇÕES</p><h1>Clientes & projetos</h1><p className="muted">Da estratégia à entrega. Gestão operacional integrada ao CRM.</p></div><button className="secondary" onClick={refresh}>Atualizar</button></div>
 <State state={metrics}/>{m&&<div className="ops-metrics">{[['Projetos',m.projects],['Em execução',m.activeProjects],['Projetos vencidos',m.overdueProjects],['Tarefas concluídas',m.completedTasks+' / '+m.tasks],['Tarefas vencidas',m.overdueTasks],['Entregas em revisão',m.pendingDeliverables]].map(([k,v])=><article className="ws-metric" key={k}><span>{k}</span><strong>{v}</strong></article>)}</div>}
 <nav className="ops-tabs" aria-label="Operação">{canClients&&<button className={tab==='clients'?'selected':''} aria-current={tab==='clients'?'page':undefined} onClick={()=>{setTab('clients');setNewProjectCustomer(null)}}>Central de clientes</button>}<button className={tab==='projects'?'selected':''} aria-current={tab==='projects'?'page':undefined} onClick={()=>setTab('projects')}>Projetos & tarefas</button></nav>
 {tab==='clients'&&canClients?<Customers rev={rev} onChange={refresh} onNewProject={newProject}/>:<>{newProjectCustomer&&canManage&&<section className="panel"><h3>Novo projeto · {newProjectCustomer.displayName}</h3><State state={owners}/>{owners.data&&<ProjectForm owners={owners.data} onCancel={()=>setNewProjectCustomer(null)} onSave={async fields=>{const r=await api<{id:string}>('/ops/projects',{customerId:newProjectCustomer.id,fields});openProject(r.id)}}/>}</section>}
 {projectId?<ProjectDetail key={projectId} id={projectId} rev={rev} onChange={refresh} onClose={()=>setProjectId(null)} account={account} canManage={canManage} canReview={canReview} owners={owners.data}/>:<Projects rev={rev} onSelect={openProject} onNew={canClients?()=>setTab('clients'):undefined}/>}</>}
 </div>
}
function Customers({rev,onChange,onNewProject}:{rev:number;onChange:()=>void;onNewProject:(c:Customer)=>void}){
 const [page,setPage]=useState(0),[search,setSearch]=useState(''),[q,setQ]=useState(''),[selected,setSelected]=useState<Customer|null>(null),[create,setCreate]=useState(false);
 const r=useData<Page<Customer>>('/ops/customers?q='+encodeURIComponent(q)+'&page='+page,rev);
 function updated(){setSelected(null);setCreate(false);setPage(0);onChange()}
 return <><div className="ws-subheading"><h2>Central de clientes</h2><button className="primary" onClick={()=>{setSelected(null);setCreate(v=>!v)}}>+ Novo cliente</button></div>
 <p className="muted">Clientes convertidos no CRM aparecem automaticamente aqui. Cadastros incompletos podem ser complementados.</p>
 {create&&<section className="panel"><h3>Novo cliente</h3><CustomerForm onCancel={()=>setCreate(false)} onSave={async(d,fields)=>{await api('/ops/customers',{email:str(d,'email'),fields});updated()}}/></section>}
 {selected&&<section className="panel" key={selected.id+':'+selected.version}><div className="ops-heading"><h3>{selected.displayName}</h3><button className="secondary" onClick={()=>setSelected(null)}>Fechar</button></div><CustomerForm customer={selected} onSave={async(_,fields)=>{await api('/ops/customers/'+selected.id+'/update',{fields,version:selected.version});updated()}}/><div className="actions"><button className="secondary" onClick={()=>onNewProject(selected)}>+ Criar projeto para este cliente</button></div><History path={'/ops/customers/'+selected.id+'/history'} rev={rev}/></section>}
 <section className="panel"><form className="ops-search" onSubmit={e=>{e.preventDefault();setQ(search.trim());setPage(0);setSelected(null)}}><label>Buscar cliente<input value={search} onChange={e=>setSearch(e.target.value)} maxLength={120} placeholder="Nome, empresa ou e-mail"/></label><button className="secondary">Buscar</button><button className="secondary" type="button" onClick={()=>{setSearch('');setQ('');setPage(0);setSelected(null)}}>Limpar</button></form>
 <State state={r}/>{r.data?.items.length===0&&<p className="muted">Nenhum cliente nesta página.</p>}<div className="ops-cards">{r.data?.items.map(c=><article className="ops-card" key={c.id}><small>{c.kind==='UNDEFINED'?'Cadastro a complementar':c.kind}</small><h3>{c.displayName}</h3><p>{c.company||c.legalName||'—'}</p><small>{c.email}</small><div className="actions"><button className="secondary" onClick={()=>{setCreate(false);setSelected(c)}}>Cadastro</button><button className="secondary" onClick={()=>onNewProject(c)}>Novo projeto</button></div></article>)}</div><Pager page={page} more={!!r.data?.hasMore} setPage={setPage}/></section></>
}
function CustomerForm({customer,onSave,onCancel}:{customer?:Customer;onSave:(d:FormData,fields:Record<string,string>)=>Promise<void>;onCancel?:()=>void}){
 const fields=[['displayName','Nome de contato',120],['company','Empresa / marca',120],['legalName','Nome civil / razão social',160],['document','CPF / CNPJ (opcional)',24],['phone','Telefone',40],['address','Endereço',240],['city','Município',100],['state','UF',2],['postalCode','CEP',10]] as const;
 return <FormShell onCancel={onCancel} action={d=>onSave(d,{...Object.fromEntries(fields.map(([k])=>[k,str(d,k)])),kind:str(d,'kind')})}>
 <label>E-mail<input name="email" type="email" required maxLength={254} defaultValue={customer?.email??''} readOnly={!!customer}/></label><label>Tipo<select name="kind" defaultValue={customer?.kind??'UNDEFINED'}><option value="UNDEFINED">A definir</option><option value="PF">Pessoa física</option><option value="PJ">Pessoa jurídica</option></select></label>
 {fields.map(([k,l,max])=><label key={k}>{l}<input name={k} maxLength={max} defaultValue={customer?.[k]??''} required={k==='displayName'}/></label>)}<p className="muted ops-wide">Documento opcional; validação de formato, sem consulta fiscal. O e-mail de identificação permanece fixo para preservar o vínculo com o CRM.</p>
 </FormShell>
}
function Projects({rev,onSelect,onNew}:{rev:number;onSelect:(id:string)=>void;onNew?:()=>void}){
 const [status,setStatus]=useState(''),[page,setPage]=useState(0);
 const r=useData<Page<Project>>('/ops/projects?status='+status+'&page='+page,rev);
 return <section className="panel"><div className="ops-heading"><h2>Carteira de projetos</h2>{onNew&&<button className="primary" onClick={onNew}>+ Criar pelo cliente</button>}</div>
 <div className="ops-filter"><label>Status<select value={status} onChange={e=>{setStatus(e.target.value);setPage(0)}}><option value="">Todos</option><Options items={projectStates}/></select></label></div><State state={r}/>{r.data?.items.length===0&&<p className="muted">Nenhum projeto disponível nesta página.</p>}
 <div className="ops-cards">{r.data?.items.map(p=><button className="ops-card ops-project-card" key={p.id} onClick={()=>onSelect(p.id)}><span className="ops-chip">{label(projectStates,p.status)}</span><h3>{p.title}</h3><p>{p.customerName}</p><small>Responsável: {p.ownerName}</small><small>Prazo: {date(p.dueOn)} · {label(priorities,p.priority)}</small>{!closed(p)&&p.dueOn<today()&&<span className="ops-late">Prazo vencido</span>}</button>)}</div><Pager page={page} more={!!r.data?.hasMore} setPage={setPage}/></section>
}
function OwnerSelect({name,owners,current,currentName}:{name:string;owners:Owner[];current?:string;currentName?:string}){
 return <select name={name} required defaultValue={current??''}><option value="" disabled>Selecione</option>{current&&!owners.some(o=>o.id===current)&&<option value={current}>{currentName??'Responsável anterior'} (inativo)</option>}{owners.map(o=><option key={o.id} value={o.id}>{o.displayName}</option>)}</select>
}
function ProjectForm({project,owners,onSave,onCancel}:{project?:Project;owners:Owner[];onSave:(fields:Record<string,string>,status:string)=>Promise<void>;onCancel:()=>void}){
 return <FormShell onCancel={onCancel} action={d=>onSave(Object.fromEntries(['title','description','ownerId','priority','startOn','dueOn'].map(k=>[k,str(d,k)])),str(d,'status'))}>
 <label className="ops-wide">Título<input name="title" defaultValue={project?.title} required maxLength={160}/></label><label>Responsável<OwnerSelect name="ownerId" owners={owners} current={project?.ownerId} currentName={project?.ownerName}/></label><label>Prioridade<select name="priority" defaultValue={project?.priority??'NORMAL'}><Options items={priorities}/></select></label><label>Início<input type="date" name="startOn" required defaultValue={project?.startOn??today()}/></label><label>Prazo<input type="date" name="dueOn" required defaultValue={project?.dueOn}/></label>{project&&<label>Status<select name="status" defaultValue={project.status}><Options items={projectStates}/></select></label>}<label className="ops-wide">Escopo / descrição<textarea name="description" rows={4} maxLength={3000} defaultValue={project?.description}/></label>{project&&<p className="muted ops-wide">Concluir exige todas as tarefas concluídas. Encerrar ou cancelar é definitivo nesta versão.</p>}
 </FormShell>
}
function ProjectDetail({id,rev,onChange,onClose,account,canManage,canReview,owners}:{id:string;rev:number;onChange:()=>void;onClose:()=>void;account:Account;canManage:boolean;canReview:boolean;owners:Owner[]|null}){
 const r=useData<Project>('/ops/projects/'+id,rev);
 const [editing,setEditing]=useState(false),[newTask,setNewTask]=useState(false),[selected,setSelected]=useState<Task|null>(null);
 const [stageFilter,setStageFilter]=useState('ALL');
 const p=r.data;
 function changed(){setEditing(false);setNewTask(false);setSelected(null);onChange()}
 return <><section className="panel"><div className="ops-heading"><div><p className="kicker">PROJETO / DETALHES</p><h2>{p?.title??'Projeto'}</h2></div><button className="secondary" onClick={onClose}>Voltar à carteira</button></div><State state={r}/>{p&&<>
 <div className="ops-project-meta"><span>{p.customerName}</span><span className="ops-chip">{label(projectStates,p.status)}</span><span>{label(priorities,p.priority)}</span><span>Responsável: {p.ownerName}</span></div><p className="ops-text">{p.description||'Sem descrição.'}</p>
 <div className="ops-timeline"><div><small>Início</small><strong>{date(p.startOn)}</strong></div><div className="ops-timeline-line"/><div><small>Prazo final</small><strong>{date(p.dueOn)}</strong></div></div>
 {canManage&&!closed(p)&&<div className="actions"><button className="secondary" disabled={!owners} onClick={()=>{setEditing(v=>!v);setNewTask(false);setSelected(null)}}>Editar projeto</button><button className="primary" disabled={!owners} onClick={()=>{setNewTask(v=>!v);setEditing(false);setSelected(null)}}>+ Nova tarefa</button></div>}
 {canManage&&editing&&owners&&<ProjectForm key={p.version} project={p} owners={owners} onCancel={()=>setEditing(false)} onSave={async(fields,status)=>{await api('/ops/projects/'+id+'/update',{fields,status,version:p.version});changed()}}/>}
 {canManage&&newTask&&owners&&<TaskForm project={p} owners={owners} onCancel={()=>setNewTask(false)} onSave={async fields=>{await api('/ops/projects/'+id+'/tasks',fields);changed()}}/>}
 </>}</section>
 {p&&<>{selected&&<TaskDetail key={selected.id+':'+selected.version} task={selected} project={p} account={account} canManage={canManage} canReview={canReview} owners={owners} rev={rev} onChange={changed} onClose={()=>setSelected(null)}/>}
 <div className="ws-subheading"><h2>Quadro de tarefas</h2><small>Ordenadas por prazo</small></div><label className="ws-board-filter">Exibir etapa<select value={stageFilter} onChange={e=>setStageFilter(e.target.value)}><option value="ALL">Todas as etapas</option>{taskStates.map(([s,l])=><option key={s} value={s}>{l}</option>)}</select></label><div className={'ops-board'+(stageFilter!=='ALL'?' ws-board-single':'')}>{taskStates.filter(([s])=>stageFilter==='ALL'||stageFilter===s).map(([s,l])=><TaskColumn key={s} id={id} status={s} title={l} rev={rev} onSelect={t=>{setSelected(t);setEditing(false);setNewTask(false)}}/>)}</div>
 <section className="panel"><History path={'/ops/projects/'+id+'/history'} rev={rev}/></section></>}</>
}
function TaskColumn({id,status,title,rev,onSelect}:{id:string;status:string;title:string;rev:number;onSelect:(t:Task)=>void}){
 const [page,setPage]=useState(0);const r=useData<Page<Task>>('/ops/projects/'+id+'/tasks?status='+status+'&page='+page,rev);
 return <section className="ops-column"><header><h3>{title}</h3><small>{r.data?.items.length??'—'}</small></header><State state={r}/>{r.data?.items.length===0&&<p className="muted">Sem tarefas nesta página.</p>}{r.data?.items.map(t=><button className="ops-task" key={t.id} onClick={()=>onSelect(t)}><span className="ops-chip">{label(priorities,t.priority)}</span><strong>{t.title}</strong><small>{t.assigneeName}</small><small className={t.status!=='DONE'&&t.dueOn<today()?'ops-late':''}>{date(t.dueOn)}</small></button>)}<Pager page={page} more={!!r.data?.hasMore} setPage={setPage}/></section>
}
function TaskForm({project,task,owners,onSave,onCancel}:{project:Project;task?:Task;owners:Owner[];onSave:(fields:Record<string,string>)=>Promise<void>;onCancel:()=>void}){
 return <FormShell onCancel={onCancel} action={d=>onSave(Object.fromEntries(['title','description','assigneeId','priority','dueOn'].map(k=>[k,str(d,k)])))}>
 <label className="ops-wide">Título da tarefa<input name="title" maxLength={160} required defaultValue={task?.title}/></label><label>Responsável<OwnerSelect name="assigneeId" owners={owners} current={task?.assigneeId} currentName={task?.assigneeName}/></label><label>Prioridade<select name="priority" defaultValue={task?.priority??'NORMAL'}><Options items={priorities}/></select></label><label>Prazo<input name="dueOn" type="date" required min={project.startOn} max={project.dueOn} defaultValue={task?.dueOn??project.dueOn}/></label><label className="ops-wide">Descrição<textarea name="description" maxLength={3000} rows={3} defaultValue={task?.description}/></label>
 </FormShell>
}
function TaskDetail({task,project,account,canManage,canReview,owners,rev,onChange,onClose}:{task:Task;project:Project;account:Account;canManage:boolean;canReview:boolean;owners:Owner[]|null;rev:number;onChange:()=>void;onClose:()=>void}){
 const [editing,setEditing]=useState(false),[page,setPage]=useState(0),[review,setReview]=useState<Deliverable|null>(null);
 const r=useData<Page<Deliverable>>('/ops/tasks/'+task.id+'/deliverables?page='+page,rev);
 const work=!closed(project)&&(canManage||task.assigneeId===account.id);
 return <section className="panel"><div className="ops-heading"><div><p className="kicker">TAREFA / {label(taskStates,task.status)}</p><h2>{task.title}</h2></div><button className="secondary" onClick={onClose}>Fechar</button></div><p className="muted">{task.assigneeName} · {label(priorities,task.priority)} · Prazo: {date(task.dueOn)}</p><p className="ops-text">{task.description||'Sem descrição.'}</p>
 {canManage&&work&&task.status!=='DONE'&&owners&&<><button className="secondary" onClick={()=>setEditing(v=>!v)}>Editar tarefa</button>{editing&&<TaskForm project={project} task={task} owners={owners} onCancel={()=>setEditing(false)} onSave={async fields=>{await api('/ops/tasks/'+task.id+'/update',{fields,version:task.version});onChange()}}/>}</>}
 {work&&(canManage||task.status!=='DONE')&&<div className="ops-block"><h3>Andamento</h3><FormShell caption="Salvar etapa" action={async d=>{await api('/ops/tasks/'+task.id+'/status',{status:str(d,'status'),version:task.version});onChange()}}><label>Etapa<select name="status" defaultValue={task.status}><Options items={canManage?taskStates:taskStates.filter(([k])=>k!=='DONE')}/></select></label></FormShell></div>}
 <div className="ops-block"><h3>Entregáveis & aprovação</h3><p className="muted">Cada envio é uma versão preservada. Use links HTTPS com acesso restrito à equipe; não inclua tokens ou senhas.</p>
 {work&&task.status!=='DONE'&&<FormShell caption="Enviar para revisão" action={async d=>{await api('/ops/tasks/'+task.id+'/deliverables',{title:str(d,'title'),artifactUrl:str(d,'artifactUrl')});onChange()}}><label>Nome da versão<input name="title" required maxLength={160}/></label><label>Link do material<input name="artifactUrl" type="url" required maxLength={1000} placeholder="https://..."/></label></FormShell>}
 <State state={r}/>{r.data?.items.length===0&&<p className="muted">Nenhuma versão enviada.</p>}{r.data?.items.map(d=><article className="ops-delivery" key={d.id}><div className="ops-heading"><strong>{d.title}</strong><span className={'ops-chip '+(d.status==='REJECTED'?'ops-late':'')}>{label(deliveryStates,d.status)}</span></div><small>{d.submitterName} · {time(d.createdAt)}</small><p className="ops-text"><a href={d.artifactUrl} target="_blank" rel="noopener noreferrer">{d.artifactUrl}</a></p>{d.reviewedAt&&<p className="ops-text">Revisão: {d.reviewerName} · {time(d.reviewedAt)} · {d.reviewNote||'Sem observação.'}</p>}{canReview&&!closed(project)&&d.status==='PENDING'&&<button className="secondary" onClick={()=>setReview(d)}>Revisar versão</button>}{review?.id===d.id&&<FormShell caption="Confirmar revisão" onCancel={()=>setReview(null)} action={async data=>{await api('/ops/deliverables/'+d.id+'/review',{status:str(data,'status'),note:str(data,'note')});setReview(null);onChange()}}><label>Decisão<select name="status"><option value="APPROVED">Aprovar</option><option value="REJECTED">Rejeitar</option></select></label><label>Observação (obrigatória ao rejeitar)<textarea name="note" maxLength={1000} rows={3}/></label></FormShell>}</article>)}
 <Pager page={page} more={!!r.data?.hasMore} setPage={setPage}/></div></section>
}
