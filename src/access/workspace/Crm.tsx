import { useEffect, useState, type FormEvent } from 'react';
import { api, message, type Account, type Page } from '../api';
import './crm.css';

const stages=[['NEW','Novos'],['CONTACTED','Em contato'],['QUALIFIED','Qualificados'],['PROPOSAL','Em proposta'],['WON','Ganhos'],['LOST','Perdidos']] as const;
type Stage=typeof stages[number][0];
const services=['Design e identidade','Publicidade e performance','Sites e plataformas','Estratégia e crescimento'];
type Lead={id:string;source:'WEB'|'MANUAL';displayName:string;email:string;company:string;service:string;briefing:string;stage:Stage;ownerId:string|null;ownerName:string|null;followUpAt:string|null;customerId:string|null;version:number;createdAt:string};
type Event={id:string;action:string;detail:string;actorName:string|null;occurredAt:string};
type Owner={id:string;displayName:string};
type Metrics={total:number;open:number;won:number;lost:number;overdue:number;newCount:number;conversionRate:number|null};
const fmt=(v:string)=>new Date(v).toLocaleString('pt-BR');
const stageLabel=(v:Stage)=>stages.find(([s])=>s===v)?.[1]??v;
function localDate(v:string|null){if(!v)return '';const d=new Date(v);return new Date(d.getTime()-d.getTimezoneOffset()*60000).toISOString().slice(0,16)}
function useData<T>(path:string|null,rev:number){
  const [state,setState]=useState<{data:T|null;error:string;loading:boolean}>({data:null,error:'',loading:!!path});
  useEffect(()=>{let live=true;setState({data:null,error:'',loading:!!path});
    if(path)api<T>(path).then(data=>{if(live)setState({data,error:'',loading:false})}).catch(e=>{if(live)setState({data:null,error:message(e),loading:false})});
    return()=>{live=false};
  },[path,rev]);return state;
}
export function Crm({account,canAssign,canConvert}:{account:Account;canAssign:boolean;canConvert:boolean}){
 const [rev,setRev]=useState(0),[showCreate,setShowCreate]=useState(false),[selected,setSelected]=useState<Lead|null>(null);
 const [stageFilter,setStageFilter]=useState<Stage|'ALL'>('ALL');
 const metrics=useData<Metrics>('/crm/metrics',rev);
 const owners=useData<Owner[]>(canAssign?'/crm/owners':null,rev);
 const refresh=()=>setRev(v=>v+1);
 function changed(){setSelected(null);refresh()}
 const m=metrics.data;
 return <div className="crm">
  <div className="ws-heading"><div><p className="kicker">MOZART / COMERCIAL</p><h1>Oportunidades</h1><p className="muted">{canAssign?'Funil comercial da agência.':'Oportunidades atribuídas à sua conta.'}</p></div><div className="actions"><button className="secondary" onClick={()=>{setSelected(null);refresh()}}>Atualizar</button><button className="primary" onClick={()=>setShowCreate(v=>!v)}>{showCreate?'Fechar cadastro':'+ Nova oportunidade'}</button></div></div>
  {metrics.error&&<p className="error" role="alert">{metrics.error}</p>}
  {metrics.loading&&<p role="status">Carregando indicadores…</p>}
  {m&&<div className="crm-metrics">{[['Oportunidades',m.total],['Em andamento',m.open],['Ganhos',m.won],['Perdidos',m.lost],['Retornos vencidos',m.overdue],['Conversão de encerradas',m.conversionRate===null?'—':m.conversionRate.toLocaleString('pt-BR',{minimumFractionDigits:1,maximumFractionDigits:1})+'%']].map(([title,value])=><article key={title} className="ws-metric"><span>{title}</span><strong>{value}</strong></article>)}</div>}
  {showCreate&&<Create onDone={()=>{setShowCreate(false);refresh()}} onClose={()=>setShowCreate(false)}/>}
  {selected&&<Detail key={selected.id+':'+selected.version} lead={selected} account={account} canAssign={canAssign} canConvert={canConvert} owners={owners.data} ownerError={owners.error} onDone={changed} onClose={()=>setSelected(null)}/>}
  <div className="ws-subheading"><h2>Pipeline comercial</h2><small>20 oportunidades por página</small></div>
  <label className="ws-board-filter">Exibir etapa<select value={stageFilter} onChange={e=>setStageFilter(e.target.value as Stage|'ALL')}><option value="ALL">Todas as etapas</option>{stages.map(([s,l])=><option value={s} key={s}>{l}</option>)}</select></label>
  <div className={'crm-board'+(stageFilter!=='ALL'?' ws-board-single':'')} aria-label="Pipeline de oportunidades">
   {stages.filter(([stage])=>stageFilter==='ALL'||stageFilter===stage).map(([stage,label])=><Column key={stage} stage={stage} label={label} rev={rev} onSelect={setSelected}/>)}
  </div>
 </div>
}
function Column({stage,label,rev,onSelect}:{stage:Stage;label:string;rev:number;onSelect:(l:Lead)=>void}){
 const [page,setPage]=useState(0);const state=useData<Page<Lead>>('/crm/leads?stage='+stage+'&page='+page,rev);
 return <section className={'crm-column crm-'+stage.toLowerCase()}><header><h3>{label}</h3><span>{state.data?state.data.items.length:'—'}</span></header>
  {state.loading&&<p className="muted" role="status">Carregando…</p>}
  {state.error&&<p className="error" role="alert">{state.error}</p>}
  {state.data?.items.length===0&&<p className="crm-empty">Nenhuma oportunidade nesta página.</p>}
  {state.data?.items.map(l=><button className="crm-lead" key={l.id} onClick={()=>onSelect(l)}><span className="crm-source">{l.source==='WEB'?'Institucional':'Manual'}</span><strong>{l.displayName}</strong>{l.company&&<small>{l.company}</small>}<span className="crm-service">{l.service}</span><small>{l.ownerName??'Sem responsável'}</small>{l.followUpAt&&<span className={'crm-date'+(new Date(l.followUpAt).getTime()<=Date.now()?' late':'')}>Retorno: {fmt(l.followUpAt)}</span>}</button>)}
  <div className="crm-pager"><button className="secondary" disabled={page===0} onClick={()=>setPage(p=>p-1)} aria-label={'Página anterior de '+label}>←</button><small>{page+1}</small><button className="secondary" disabled={!state.data?.hasMore} onClick={()=>setPage(p=>p+1)} aria-label={'Próxima página de '+label}>→</button></div>
 </section>
}
function Create({onDone,onClose}:{onDone:()=>void;onClose:()=>void}){
 const [busy,setBusy]=useState(false),[error,setError]=useState('');
 async function submit(e:FormEvent<HTMLFormElement>){e.preventDefault();if(busy)return;const d=new FormData(e.currentTarget);setBusy(true);setError('');
 try{await api('/crm/leads',{displayName:d.get('name'),email:d.get('email'),company:d.get('company'),service:d.get('service'),briefing:d.get('briefing')});onDone()}catch(e){setError(message(e))}finally{setBusy(false)}}
 return <section className="panel crm-panel"><div className="ws-subheading"><h3>Nova oportunidade</h3><button className="secondary" disabled={busy} onClick={onClose}>Fechar</button></div><form className="crm-form" onSubmit={submit}>
 <label>Nome<input name="name" required maxLength={120}/></label><label>E-mail<input name="email" type="email" required maxLength={254}/></label><label>Empresa<input name="company" maxLength={120}/></label><label>Serviço<select name="service">{services.map(s=><option key={s}>{s}</option>)}</select></label><label className="crm-wide">Briefing<textarea name="briefing" required rows={4} maxLength={3000}/></label>
 <p className="muted crm-wide">Registre apenas contatos com fundamento legítimo para atendimento. Não inclua dados sensíveis.</p>{error&&<p className="error crm-wide" role="alert">{error}</p>}<button className="primary" disabled={busy}>{busy?'Salvando…':'Cadastrar oportunidade'}</button></form></section>
}
function Detail({lead,account,canAssign,canConvert,owners,ownerError,onDone,onClose}:{lead:Lead;account:Account;canAssign:boolean;canConvert:boolean;owners:Owner[]|null;ownerError:string;onDone:()=>void;onClose:()=>void}){
 const [busy,setBusy]=useState(false),[error,setError]=useState(''),[notice,setNotice]=useState(''),[confirm,setConfirm]=useState(false),[page,setPage]=useState(0),[rev,setRev]=useState(0);
 const history=useData<Page<Event>>('/crm/leads/'+lead.id+'/history?page='+page,rev);
 async function update(e:FormEvent<HTMLFormElement>){e.preventDefault();if(busy)return;const d=new FormData(e.currentTarget);setBusy(true);setError('');
 try{const date=String(d.get('followUp')??'');await api('/crm/leads/'+lead.id+'/update',{stage:d.get('stage'),ownerId:canAssign?(d.get('owner')||null):lead.ownerId,followUpAt:date?new Date(date).toISOString():null,version:lead.version});onDone()}catch(e){setError(message(e))}finally{setBusy(false)}}
 async function note(e:FormEvent<HTMLFormElement>){e.preventDefault();if(busy)return;const form=e.currentTarget;const d=new FormData(form);setBusy(true);setError('');setNotice('');
 try{await api('/crm/leads/'+lead.id+'/note',{text:d.get('note')});form.reset();setPage(0);setRev(v=>v+1);setNotice('Contato registrado.')}catch(e){setError(message(e))}finally{setBusy(false)}}
 async function convert(){if(busy)return;setBusy(true);setError('');try{await api('/crm/leads/'+lead.id+'/convert',{version:lead.version});onDone()}catch(e){setError(message(e))}finally{setBusy(false)}}
 const eligible=canConvert&&['QUALIFIED','PROPOSAL'].includes(lead.stage);
 return <section className="panel crm-panel"><div className="ws-subheading"><div><p className="kicker">OPORTUNIDADE / {stageLabel(lead.stage)}</p><h2>{lead.displayName}</h2></div><button className="secondary" disabled={busy} onClick={onClose}>Fechar detalhes</button></div>
 <div className="crm-detail"><div><p className="muted">{lead.email}{lead.company?' · '+lead.company:''}</p><p>{lead.service} · {lead.source==='WEB'?'Institucional':'Manual'}</p><small>Entrada: {fmt(lead.createdAt)}</small><h3>Briefing</h3><p className="crm-brief">{lead.briefing}</p>{lead.customerId&&<p className="notice">Cliente vinculado: {lead.customerId}</p>}</div>
 <div>{lead.stage!=='WON'&&<form onSubmit={update}><label>Etapa<select name="stage" defaultValue={lead.stage}>{stages.filter(([s])=>s!=='WON').map(([s,l])=><option key={s} value={s}>{l}</option>)}</select></label>
 {canAssign?<label>Responsável<select name="owner" defaultValue={lead.ownerId??''} disabled={!owners||busy}><option value="">Sem responsável</option>{lead.ownerId&&!owners?.some(o=>o.id===lead.ownerId)&&<option value={lead.ownerId}>{lead.ownerName??'Responsável anterior'} (fora da lista ativa)</option>}{owners?.map(o=><option key={o.id} value={o.id}>{o.displayName}</option>)}</select></label>:<p className="muted">Responsável: {lead.ownerName??account.displayName}</p>}
 {ownerError&&<p className="error">{ownerError}</p>}<label>Próximo retorno<input type="datetime-local" name="followUp" defaultValue={localDate(lead.followUpAt)}/></label><button className="primary" disabled={busy||(canAssign&&!owners)}>Salvar andamento</button></form>}
 {eligible&&<div className="crm-convert">{confirm?<><p>Confirma o ganho comercial e o vínculo de cliente pelo e-mail informado? Não cria contrato ou cobrança.</p><div className="actions"><button className="primary" disabled={busy} onClick={convert}>Confirmar conversão</button><button className="secondary" disabled={busy} onClick={()=>setConfirm(false)}>Cancelar</button></div></>:<button className="secondary" disabled={busy} onClick={()=>setConfirm(true)}>Converter em cliente</button>}</div>}</div></div>
 {error&&<p className="error" role="alert">{error}</p>}{notice&&<p className="notice" role="status">{notice}</p>}
 <div className="crm-history"><h3>Histórico de atendimento</h3><form onSubmit={note}><label>Registrar contato ou observação<textarea name="note" required maxLength={2000} rows={3}/></label><button className="secondary" disabled={busy}>Registrar</button></form>
 {history.loading&&<p role="status">Carregando histórico…</p>}{history.error&&<p className="error">{history.error}</p>}{history.data?.items.map(h=><article key={h.id} className="crm-history-item"><small>{fmt(h.occurredAt)} · {h.actorName??'Institucional'}</small><p>{h.detail}</p></article>)}
 <div className="pagination"><button className="secondary" disabled={page===0} onClick={()=>setPage(p=>p-1)}>Anterior</button><span>Página {page+1}</span><button className="secondary" disabled={!history.data?.hasMore} onClick={()=>setPage(p=>p+1)}>Próxima</button></div></div>
 </section>
}
