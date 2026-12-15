import { useEffect, useState, type FormEvent, type ReactNode } from 'react';
import { api, ApiError, message, type Account, type Page } from '../api';
import './workspace.css';
import { Crm } from './Crm';
import { Operations } from './Operations';
import { Commercial } from './Commercial';
import { Finance } from './Finance';

type Dashboard={activeAccounts:number;inactiveAccounts:number;activeAdmins:number;pendingInvitations:number;activeSessions:number;successfulLogins24h:number;failedLogins24h:number;passwordResets24h:number};
type Settings={displayName:string;contactEmail:string;contactPhone:string;version:number;updatedAt:string};
type Audit={id:string;category:string;action:string;actorId:string|null;actorName:string|null;subjectId:string|null;occurredAt:string};
type Notification={id:string;action:string;occurredAt:string;read:boolean};
type Notifications={items:Notification[];unread:number;hasMore:boolean};
type Section='home'|'finance'|'commercial'|'crm'|'operations'|'team'|'notifications'|'settings'|'audit'|'profile';
const paths:Record<string,ReactNode>={
  operations:<><rect x="3" y="6" width="18" height="15" rx="2"/><path d="M8 6V3h8v3M3 12h18m-11 0v3h4v-3"/></>,
  finance:<><rect x="3" y="5" width="18" height="14" rx="2"/><path d="M3 10h18M7 15h4"/></>,
  commercial:<><rect x="4" y="3" width="16" height="18" rx="2"/><path d="M8 8h8M8 12h8M8 16h5"/></>,
  crm:<><rect x="3" y="4" width="18" height="16" rx="2"/><path d="M9 4v16M15 4v16M5 8h2m4 4h2m4-4h2"/></>,
  home:<><rect x="3" y="3" width="8" height="8" rx="1"/><rect x="13" y="3" width="8" height="5" rx="1"/><rect x="3" y="13" width="8" height="8" rx="1"/><rect x="13" y="10" width="8" height="11" rx="1"/></>,
  team:<><circle cx="9" cy="8" r="3"/><path d="M3 20v-2a6 6 0 0 1 12 0v2M16 5a3 3 0 0 1 0 6m2 3a5 5 0 0 1 3 4v2"/></>,
  notifications:<><path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4"/></>,
  settings:<><path d="M4 7h16M4 12h16M4 17h16"/><circle cx="8" cy="7" r="2" fill="currentColor"/><circle cx="15" cy="12" r="2" fill="currentColor"/><circle cx="10" cy="17" r="2" fill="currentColor"/></>,
  audit:<><path d="M12 3 3 7v5c0 5 9 9 9 9s9-4 9-9V7zM8 12l3 3 5-6"/></>,
  profile:<><circle cx="12" cy="8" r="4"/><path d="M4 21v-2a8 8 0 0 1 16 0v2"/></>,
  menu:<path d="M4 6h16M4 12h16M4 18h16"/>,close:<path d="m6 6 12 12M18 6 6 18"/>,
  lock:<><rect x="5" y="10" width="14" height="11" rx="2"/><path d="M8 10V7a4 4 0 0 1 8 0v3"/></>,
  exit:<path d="M10 4H4v16h6M13 8l4 4-4 4m-4-4h12"/>,
  arrow:<path d="M5 12h14m-5-5 5 5-5 5"/>,
  pulse:<path d="M3 12h5l3-7 3 14 3-7h4"/>,
  refresh:<><path d="M20 11a8 8 0 1 0-2 6M20 4v7h-7"/></>
};
function Icon({name}:{name:string}){return <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{paths[name]??paths.lock}</svg>}
const labels:Record<string,string>={BOOTSTRAP:'Administrador inicial criado',LOGIN_OK:'Login realizado',LOGIN_FAILED:'Falha de autenticação',LOGIN_LIMITED:'Tentativas limitadas',LOGOUT:'Sessão encerrada',RESET_ISSUED:'Recuperação de senha solicitada',RESET_COMPLETED:'Senha redefinida',PROFILE_UPDATED:'Perfil atualizado',PROPOSAL_ACCEPTED:'Nova proposta aceita pelo cliente',INVITE:'Convite emitido',ACCEPT_INVITE:'Convite aceito',CANCEL_INVITE:'Convite cancelado',ENABLE:'Conta reativada',DISABLE:'Conta inativada',REVOKE_SESSIONS:'Sessões revogadas',SETTINGS_UPDATED:'Configurações alteradas'};
const eventLabel=(key:string)=>labels[key]??'Atualização registrada';
const format=(value:string)=>new Date(value).toLocaleString('pt-BR');

const sections:{id:Section;title:string;permission:string}[]=[
  {id:'home',title:'Visão geral',permission:'workspace:read'},{id:'crm',title:'CRM & oportunidades',permission:'crm:read'},{id:'operations',title:'Clientes & projetos',permission:'projects:read'},{id:'commercial',title:'Propostas & contratos',permission:'commercial:manage'},{id:'finance',title:'Financeiro',permission:'finance:manage'},{id:'team',title:'Equipe & acessos',permission:'iam:read'},
  {id:'notifications',title:'Notificações',permission:'notification:read'},{id:'audit',title:'Auditoria',permission:'audit:read'},
  {id:'settings',title:'Configurações',permission:'settings:read'},{id:'profile',title:'Meu perfil',permission:'profile:manage'}
];
const permissionLabels:Record<string,string>={'finance:manage':'Administrar finanças da agência','commercial:manage':'Gerenciar propostas e contratos','clients:manage':'Gerenciar cadastro de clientes','projects:read':'Consultar projetos autorizados','projects:manage':'Gerenciar projetos e atribuições','tasks:work':'Executar tarefas próprias','deliverables:review':'Revisar entregas','crm:read':'Consultar oportunidades autorizadas','crm:manage':'Gerenciar oportunidades autorizadas','crm:assign':'Atribuir responsáveis','crm:convert':'Converter em cliente','workspace:read':'Acessar painel','profile:manage':'Gerenciar próprio perfil','notification:read':'Ler notificações próprias','notification:manage':'Marcar notificações próprias','dashboard:read':'Consultar indicadores executivos','iam:read':'Consultar equipe','iam:manage':'Gerenciar equipe e convites','settings:read':'Consultar configurações','settings:manage':'Alterar configurações','audit:read':'Consultar auditoria'};
function useResource<T>(path:string|null, revision:number){
  const [state,setState]=useState<{data:T|null;error:string;loading:boolean}>({data:null,error:'',loading:true});
  useEffect(()=>{let live=true;setState({data:null,error:'',loading:!!path});
    if(path)api<T>(path).then(data=>{if(live)setState({data,error:'',loading:false})}).catch(e=>{if(live)setState({data:null,error:message(e),loading:false})});
    return()=>{live=false};
  },[path,revision]);return state;
}
function Status({loading,error,onRetry}:{loading:boolean;error:string;onRetry:()=>void}){
  if(loading)return <p className="ws-loading" role="status">Carregando dados…</p>;
  if(error)return <div className="ws-empty"><p className="error" role="alert">{error}</p><button className="secondary" onClick={onRetry}>Tentar novamente</button></div>;
  return null;
}
function Pager({page,more,setPage}:{page:number;more:boolean;setPage:(p:number)=>void}){return <div className="pagination"><button className="secondary" disabled={page===0} onClick={()=>setPage(page-1)}>Anterior</button><span>Página {page+1}</span><button className="secondary" disabled={!more} onClick={()=>setPage(page+1)}>Próxima</button></div>}
export function Workspace({account,busy,error,onAccount,onLogout,onExpired,team}:{account:Account;busy:boolean;error:string;onAccount:(a:Account)=>void;onLogout:()=>void;onExpired:()=>void;team:ReactNode}){
  const [section,setSection]=useState<Section>('home');
  const [collapsed,setCollapsed]=useState(false);
  const [mobile,setMobile]=useState(false);
  const [rev,setRev]=useState(0);
  const [bellRev,setBellRev]=useState(0);
  const caps=useResource<{permissions:string[]}>('/workspace/capabilities',rev);
  const permissions=caps.data?.permissions??[];
  const allowed=(p:string)=>permissions.includes(p);
  const canNotify=allowed('notification:read');
  const bell=useResource<Notifications>(canNotify?'/workspace/notifications?page=0':null,bellRev);
  useEffect(()=>{if(!canNotify)return;const timer=window.setInterval(()=>{if(document.visibilityState==='visible')setBellRev(v=>v+1)},30000);return()=>window.clearInterval(timer)},[canNotify]);
  const visible=sections.filter(s=>allowed(s.permission));
  const groups=[{label:"Workspace",ids:["home","crm","operations","commercial","finance"]},{label:"Administração",ids:["team","notifications","audit","settings","profile"]}];
  const selected=visible.find(s=>s.id===section)??visible[0];
  const current=selected?.id;
  function navigate(id:Section){setSection(id);setMobile(false);setBellRev(v=>v+1);window.scrollTo(0,0)}
  useEffect(()=>{if(!mobile)return;const key=(e:KeyboardEvent)=>{if(e.key==='Escape')setMobile(false)};window.addEventListener('keydown',key);return()=>window.removeEventListener('keydown',key)},[mobile]);
  const refresh=()=>setRev(v=>v+1);
  return <div className={'ws-shell'+(collapsed?' ws-collapsed':'')+(mobile?' ws-mobile-open':'')}>
    {mobile&&<button className="ws-overlay" aria-label="Fechar navegação" onClick={()=>setMobile(false)}/>}
    <aside className="ws-sidebar" aria-label="Navegação administrativa">
      <div className="ws-brand"><a href="/" aria-label="MozArt institucional"><img src="/brand/emblem.svg" alt="" width="44" height="44"/><span>MozArt<small>WORKSPACE</small></span></a><button className="ws-collapse" aria-label={collapsed?'Expandir menu':'Recolher menu'} aria-expanded={!collapsed} onClick={()=>setCollapsed(v=>!v)}><Icon name="menu"/></button></div>
      <div className="ws-nav">{groups.map(group=>{const items=visible.filter(s=>group.ids.includes(s.id));return items.length>0&&<div key={group.label} className="ws-nav-group"><p className="ws-nav-label">{group.label}</p><nav aria-label={group.label}>{items.map(s=><button key={s.id} title={s.title} aria-label={s.title} className={current===s.id?'ws-nav-item active':'ws-nav-item'} aria-current={current===s.id?'page':undefined} onClick={()=>navigate(s.id)}><Icon name={s.id}/><span>{s.title}</span>{s.id==='notifications'&&!!bell.data?.unread&&<b>{bell.data.unread>99?'99+':bell.data.unread}</b>}</button>)}</nav></div>})}</div>
      <div className="ws-sidebar-bottom"><span className="ws-status-dot"/><span>Ambiente administrativo<small>One World Software</small></span></div>
    </aside>
    <div className="ws-stage">
      <header className="ws-topbar"><div className="ws-breadcrumb"><button className="ws-mobile-toggle" aria-label="Abrir navegação" aria-expanded={mobile} onClick={()=>setMobile(true)}><Icon name="menu"/></button><span>Workspace</span><span aria-hidden="true">/</span><strong>{selected?.title??'Acesso'}</strong></div><div className="ws-top-actions">
        {allowed('notification:read')&&<button className="ws-icon-button" title="Notificações" aria-label="Notificações" onClick={()=>navigate('notifications')}><Icon name="notifications"/>{!!bell.data?.unread&&<i/>}</button>}
        <button className="ws-user" onClick={()=>navigate('profile')} disabled={!allowed('profile:manage')}><span className="ws-avatar">{account.displayName.trim().slice(0,2).toUpperCase()}</span><span>{account.displayName}<small>{account.role==='ADMIN'?'Administrador':'Colaborador'}</small></span></button><button className="ws-icon-button" aria-label="Sair" title="Sair" onClick={onLogout} disabled={busy}><Icon name="exit"/></button>
      </div></header>
      <main className="ws-content" id="workspace-content">
        {error&&<p className="error" role="alert">{error}</p>}
        <Status loading={caps.loading} error={caps.error} onRetry={refresh}/>
        {caps.error&&<button className="secondary" onClick={onExpired}>Voltar ao login</button>}
        {current==='home'&&<Overview account={account} permissions={permissions} navigate={navigate}/>}
        {current==='crm'&&<Crm account={account} canAssign={allowed('crm:assign')} canConvert={allowed('crm:convert')}/>}
        {current==='operations'&&<Operations account={account} canManage={allowed('projects:manage')} canClients={allowed('clients:manage')} canReview={allowed('deliverables:review')}/>}
        {current==='commercial'&&<Commercial/>}
        {current==='finance'&&<Finance/>}
        {current==='team'&&team}
        {current==='notifications'&&<NotificationCenter onChange={()=>setBellRev(v=>v+1)}/>}
        {current==='settings'&&<SettingsPanel editable={allowed('settings:manage')}/>}
        {current==='audit'&&<AuditPanel/>}
        {current==='profile'&&<Profile account={account} permissions={permissions} onAccount={a=>{onAccount(a);setBellRev(v=>v+1)}}/>}
      </main><footer className="ws-footer"><span>© {new Date().getFullYear()} MozArt</span><span>Desenvolvido por One World Software</span><span>Workspace MozArt</span></footer>
    </div>
  </div>
}
function Heading({kicker,title,description,children}:{kicker:string;title:string;description:string;children?:ReactNode}){
  return <div className="ws-heading"><div><p className="kicker">{kicker}</p><h1>{title}</h1><p className="muted">{description}</p></div>{children}</div>
}
function Overview({account,permissions,navigate}:{account:Account;permissions:string[];navigate:(s:Section)=>void}){
 const [rev,setRev]=useState(0);const allowed=(p:string)=>permissions.includes(p);
 const today=new Date().toLocaleDateString('sv-SE',{timeZone:'America/Sao_Paulo'});
 const crm=useResource<{open:number;newCount:number;overdue:number}>(allowed('crm:read')?'/crm/metrics':null,rev);
 const ops=useResource<{activeProjects:number;overdueTasks:number;pendingDeliverables:number}>(allowed('projects:read')?'/ops/metrics':null,rev);
 const fin=useResource<{received:number;paid:number;receivable:number;payable:number}>(allowed('finance:manage')?'/finance/summary?from='+today.slice(0,7)+'-01&to='+today:null,rev);
 const security=useResource<Dashboard>(allowed('dashboard:read')?'/workspace/dashboard':null,rev);
 const money=(n:number)=>n.toLocaleString('pt-BR',{style:'currency',currency:'BRL'});
 const shortcuts=sections.filter(s=>['crm','operations','commercial','finance'].includes(s.id)&&allowed(s.permission));
 const descriptions:Partial<Record<Section,string>>={crm:'Acompanhe oportunidades e retornos.',operations:'Organize projetos, tarefas e entregas.',commercial:'Prepare propostas e formalize contratos.',finance:'Controle receitas, despesas e parcelas.'};
 const metric=(label:string,value:string|number,detail:string,icon:Section)=><button className="ws-metric ws-metric-link" key={label} onClick={()=>navigate(icon)}><div><span>{label}</span><Icon name={icon}/></div><strong>{value}</strong><small>{detail}</small></button>;
 return <>
 <Heading kicker="VISÃO GERAL" title={'Olá, '+account.displayName.split(' ')[0]+'.'} description="Acompanhe o que importa na operação da agência."><button className="secondary ws-inline" onClick={()=>setRev(v=>v+1)}><Icon name="refresh"/>Atualizar</button></Heading>
 <section className="ws-hero ws-welcome"><div><p className="kicker">SEU DIA NA MOZART</p><h2>Ideias em movimento.<br/><em>Negócios em evolução.</em></h2><p>Do primeiro contato à entrega, em um só lugar.</p><div className="actions">{allowed('crm:read')&&<button className="primary ws-inline" onClick={()=>navigate('crm')}>Oportunidades <Icon name="arrow"/></button>}{allowed('projects:read')&&<button className="secondary ws-inline" onClick={()=>navigate('operations')}>Projetos <Icon name="arrow"/></button>}</div></div><img src="/brand/emblem.svg" alt="" aria-hidden="true"/></section>
 <div className="ws-subheading"><h2>Prioridades da operação</h2><small>Indicadores atuais</small></div>
 {allowed('crm:read')&&<Status loading={crm.loading} error={crm.error} onRetry={()=>setRev(v=>v+1)}/>}
 {allowed('projects:read')&&<Status loading={ops.loading} error={ops.error} onRetry={()=>setRev(v=>v+1)}/>}
 <div className="ws-metrics ws-priority-metrics">{crm.data&&<>{metric('Oportunidades abertas',crm.data.open,crm.data.newCount+' novas oportunidades','crm')}{metric('Retornos vencidos',crm.data.overdue,'Acompanhe seus contatos','crm')}</>}{ops.data&&<>{metric('Projetos em execução',ops.data.activeProjects,ops.data.overdueTasks+' tarefas vencidas','operations')}{metric('Entregas em revisão',ops.data.pendingDeliverables,'Materiais aguardando análise','operations')}</>}</div>
 {allowed('finance:manage')&&<><div className="ws-subheading"><h2>Visão financeira</h2><button className="text-button ws-inline" onClick={()=>navigate('finance')}>Ver financeiro <Icon name="arrow"/></button></div><Status loading={fin.loading} error={fin.error} onRetry={()=>setRev(v=>v+1)}/>{fin.data&&<div className="ws-metrics ws-priority-metrics">{metric('Recebido no mês',money(fin.data.received),'Líquido de estornos','finance')}{metric('Pago no mês',money(fin.data.paid),'Líquido de estornos','finance')}{metric('A receber',money(fin.data.receivable),'Compromissos em aberto','finance')}{metric('A pagar',money(fin.data.payable),'Compromissos em aberto','finance')}</div>}</>}
 <div className="ws-subheading"><h2>Acessos rápidos</h2></div><div className="ws-quick-grid">{shortcuts.map(s=><button className="ws-quick" key={s.id} onClick={()=>navigate(s.id)}><span className="ws-quick-icon"><Icon name={s.id}/></span><span><strong>{s.title}</strong><small>{descriptions[s.id]}</small></span><Icon name="arrow"/></button>)}</div>
 {allowed('dashboard:read')&&<details className="panel ws-security"><summary>Equipe e segurança</summary><Status loading={security.loading} error={security.error} onRetry={()=>setRev(v=>v+1)}/>{security.data&&<div className="ws-two"><div><div className="ws-stat"><span>Contas ativas</span><strong>{security.data.activeAccounts}</strong></div><div className="ws-stat"><span>Convites pendentes</span><strong>{security.data.pendingInvitations}</strong></div><button className="text-button" onClick={()=>navigate('team')}>Gerenciar equipe</button></div><div><div className="ws-stat"><span>Logins nas últimas 24h</span><strong>{security.data.successfulLogins24h}</strong></div><div className="ws-stat"><span>Falhas de autenticação</span><strong>{security.data.failedLogins24h}</strong></div><button className="text-button" onClick={()=>navigate('audit')}>Consultar auditoria</button></div></div>}</details>}
 </>;
}
function NotificationCenter({onChange}:{onChange:()=>void}){
  const [page,setPage]=useState(0);const [rev,setRev]=useState(0);const [busy,setBusy]=useState(false);const [error,setError]=useState('');
  const result=useResource<Notifications>('/workspace/notifications?page='+page,rev);
  async function mark(id:string){if(busy)return;setBusy(true);setError('');try{await api<void>('/workspace/notifications/'+id+'/read',{});setRev(v=>v+1);onChange()}catch(e){setError(message(e))}finally{setBusy(false)}}
  return <><Heading kicker="CENTRAL DE NOTIFICAÇÕES" title="Suas notificações" description="Atualizações e avisos dos últimos 30 dias."><button className="secondary" onClick={()=>setRev(v=>v+1)}>Atualizar</button></Heading>
    {error&&<p className="error" role="alert">{error}</p>}<section className="panel"><Status loading={result.loading} error={result.error} onRetry={()=>setRev(v=>v+1)}/>
    {result.data&&<><h3>{result.data.unread} não lida(s)</h3>{result.data.items.length===0?<p className="muted">Nenhuma notificação nesta página.</p>:result.data.items.map(n=><article className={'ws-event'+(!n.read?' unread':'')} key={n.id}><span className="ws-event-icon"><Icon name="notifications"/></span><div><strong>{eventLabel(n.action)}</strong><small>{format(n.occurredAt)} · {n.read?'Lida':'Não lida'}</small></div>{!n.read&&<button className="secondary" disabled={busy} onClick={()=>mark(n.id)}>Marcar como lida</button>}</article>)}<Pager page={page} more={result.data.hasMore} setPage={setPage}/></>}</section></>
}
function SettingsPanel({editable}:{editable:boolean}){
  const [rev,setRev]=useState(0);const result=useResource<Settings>('/workspace/settings',rev);
  const [saved,setSaved]=useState<Settings|null>(null);const [busy,setBusy]=useState(false);const [error,setError]=useState('');const [notice,setNotice]=useState('');
  const s=saved??result.data;
  async function submit(e:FormEvent<HTMLFormElement>){e.preventDefault();if(!s||busy)return;setBusy(true);setError('');setNotice('');const data=new FormData(e.currentTarget);
    try{const next=await api<Settings>('/workspace/settings',{displayName:data.get('displayName'),contactEmail:data.get('contactEmail'),contactPhone:data.get('contactPhone'),version:s.version});setSaved(next);setNotice('Configurações salvas.')}catch(e){setError(message(e))}finally{setBusy(false)}}
  function reload(){setSaved(null);setError('');setNotice('');setRev(v=>v+1)}
  return <><Heading kicker="ADMINISTRAÇÃO / AGÊNCIA" title="Configurações" description="Dados institucionais de uso interno. Não alteram automaticamente o site público."/><section className="panel"><h3>Identificação da agência</h3><Status loading={!saved&&result.loading} error={!saved?result.error:''} onRetry={reload}/>
    {s&&<form key={s.version} className="ws-form" onSubmit={submit}><label>Nome da agência<input name="displayName" required maxLength={120} defaultValue={s.displayName} disabled={!editable||busy}/></label><label>E-mail de contato<input name="contactEmail" type="email" maxLength={254} defaultValue={s.contactEmail} disabled={!editable||busy}/></label><label>Telefone de contato<input name="contactPhone" type="tel" maxLength={40} defaultValue={s.contactPhone} disabled={!editable||busy}/></label><small>Última alteração: {format(s.updatedAt)}</small>{error&&<p className="error" role="alert">{error}</p>}{notice&&<p className="notice" role="status">{notice}</p>}<div className="actions">{editable&&<button className="primary" disabled={busy}>Salvar alterações</button>}<button type="button" className="secondary" disabled={busy} onClick={reload}>Recarregar dados</button></div></form>}
    </section><section className="panel"><h3>Integrações</h3><p className="muted">As integrações da agência são administradas pela equipe responsável.</p></section></>
}
function AuditPanel(){
  const [category,setCategory]=useState('AUTH');const [page,setPage]=useState(0);const [rev,setRev]=useState(0);const result=useResource<Page<Audit>>('/workspace/audit?category='+category+'&page='+page,rev);
  return <><Heading kicker="SEGURANÇA / RASTREABILIDADE" title="Central de auditoria" description="Consulte as atividades e alterações realizadas na agência."/><section className="panel">
    <div className="ws-filter"><label>Categoria<select value={category} onChange={e=>{setCategory(e.target.value);setPage(0)}}><option value="AUTH">Autenticação</option><option value="ADMIN">Administração</option></select></label><button className="secondary" onClick={()=>setRev(v=>v+1)}>Atualizar</button></div><Status loading={result.loading} error={result.error} onRetry={()=>setRev(v=>v+1)}/>
    {result.data&&<>{result.data.items.length===0?<p className="muted">Nenhum evento registrado nesta página.</p>:<div className="ws-table-wrap"><table className="ws-table"><thead><tr><th>Evento</th><th>Responsável / conta</th><th>Data e hora</th></tr></thead><tbody>{result.data.items.map(a=><tr key={a.id}><td>{eventLabel(a.action)}{a.subjectId&&category==='ADMIN'&&<small>Referência: {a.subjectId}</small>}</td><td>{a.actorName??'Não identificada'}</td><td>{format(a.occurredAt)}</td></tr>)}</tbody></table></div>}<Pager page={page} more={result.data.hasMore} setPage={setPage}/></>}
  </section></>
}
function Profile({account,permissions,onAccount}:{account:Account;permissions:string[];onAccount:(a:Account)=>void}){
  const [busy,setBusy]=useState(false);const [error,setError]=useState('');const [notice,setNotice]=useState('');
  async function save(e:FormEvent<HTMLFormElement>){e.preventDefault();if(busy)return;setBusy(true);setError('');setNotice('');const data=new FormData(e.currentTarget);try{onAccount(await api<Account>('/workspace/profile',{displayName:data.get('displayName')}));setNotice('Perfil atualizado.')}catch(e){setError(message(e))}finally{setBusy(false)}}
  return <><Heading kicker="IDENTIDADE / CONTA" title="Meu perfil" description="Gerencie seu nome e as permissões da sua conta."/><div className="ws-two"><section className="panel"><div className="ws-profile"><span className="ws-avatar">{account.displayName.slice(0,2).toUpperCase()}</span><div><h3>{account.displayName}</h3><small>{account.role==='ADMIN'?'Administrador':'Colaborador'}</small></div></div><form className="ws-form" onSubmit={save}><label>Nome de exibição<input name="displayName" defaultValue={account.displayName} required maxLength={120}/></label><label>E-mail da conta<input value={account.email} readOnly/></label>{error&&<p className="error" role="alert">{error}</p>}{notice&&<p className="notice" role="status">{notice}</p>}<button className="primary" disabled={busy}>Salvar perfil</button></form></section><section className="panel"><h3>Permissões efetivas</h3><p className="muted">Definidas de acordo com as responsabilidades da sua conta.</p><div className="ws-permissions">{permissions.map(p=><div key={p}><Icon name="audit"/>{permissionLabels[p]??p}</div>)}</div></section></div></>
}
