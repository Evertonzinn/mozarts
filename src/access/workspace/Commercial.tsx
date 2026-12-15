import { useEffect, useState, type FormEvent, type ReactNode } from 'react';
import { api, ApiError, message, type Page } from '../api';
import './commercial.css';

type Catalog={id:string;title:string;description:string;price:number;active:boolean;version:number};
type Customer={id:string;displayName:string;email:string;company:string};
type Project={id:string;customerId:string;title:string};
type Lead={id:string;customerId:string;displayName:string};
type Proposal={id:string;familyId:string;revision:number;customerId:string;projectId:string|null;leadId:string|null;customerName:string;customerEmail:string;title:string;terms:string;validUntil:string;subtotal:number;discount:number;total:number;status:string;decisionNote:string;version:number;mailStatus:string|null;createdAt:string};
type Line={serviceId:string;title:string;quantity:number;unitPrice:number};
type Detail={proposal:Proposal;items:Line[]};
type Contract={id:string;proposalId:string;customerId:string;title:string;terms:string;amount:number;startOn:string;endOn:string;status:string;evidence:string;version:number};
type Event={id:string;action:string;detail:string;actorName:string;occurredAt:string};
const brl=(n:number)=>n.toLocaleString('pt-BR',{style:'currency',currency:'BRL'});
const money=(n:number)=>n.toFixed(2);
const date=(s:string)=>s.split('-').reverse().join('/');
const today=()=>new Date().toLocaleDateString('sv-SE',{timeZone:'America/Sao_Paulo'});
const status:Record<string,string>={DRAFT:'Rascunho',ISSUED:'Emitida',ACCEPTED:'Aceite registrado',REJECTED:'Recusada',VOID:'Cancelada',SUPERSEDED:'Substituída',ACTIVE:'Ativo',ENDED:'Encerrado',CANCELLED:'Cancelado',RESERVED:'Envio em processamento',SUBMITTED:'Enviada',UNCERTAIN:'Envio a confirmar',MAIL_RESERVED:'Envio solicitado',MAIL_SUBMITTED:'Proposta enviada',MAIL_UNCERTAIN:'Envio a confirmar',CREATED:'Proposta criada',LINK_CREATED:'Link de aceite criado',CUSTOMER_ACCEPTED:'Proposta aceita pelo cliente',CONTRACT_CREATED:'Contrato criado',CONTRACT_ACTIVE:'Contrato ativado',CONTRACT_ENDED:'Contrato encerrado',CONTRACT_CANCELLED:'Contrato cancelado'};
const label=(v:string)=>status[v]??'Atualização registrada';
const historyDetail=(e:Event)=>e.action==='MAIL_SUBMITTED'?'Envio realizado; recebimento ainda não confirmado.':e.action==='MAIL_UNCERTAIN'?'Não foi possível confirmar o envio. Verifique antes de reenviar.':e.detail;
const str=(d:FormData,k:string)=>String(d.get(k)??'');
function useData<T>(path:string|null,rev:number){
 const key=(path??'')+'|'+rev;
 const [state,setState]=useState<{key:string;data:T|null;error:string;loading:boolean}>({key:'',data:null,error:'',loading:!!path});
 useEffect(()=>{let live=true;if(path)api<T>(path).then(data=>{if(live)setState({key,data,error:'',loading:false})}).catch(e=>{if(live)setState({key,data:null,error:message(e),loading:false})});return()=>{live=false}},[path,key]);
 return state.key===key?state:{key,data:null,error:'',loading:!!path};
}
function State({state}:{state:{loading:boolean;error:string}}){return <>{state.loading&&<p className="muted" role="status">Carregando…</p>}{state.error&&<p className="error" role="alert">{state.error}</p>}</>}
function Pager({page,more,setPage}:{page:number;more:boolean;setPage:(n:number)=>void}){return <div className="pagination"><button type="button" className="secondary" disabled={!page} onClick={()=>setPage(page-1)}>Anterior</button><span>Página {page+1}</span><button type="button" className="secondary" disabled={!more} onClick={()=>setPage(page+1)}>Próxima</button></div>}
function Form({action,children,caption='Salvar',cancel}:{action:(d:FormData)=>Promise<void>;children:ReactNode;caption?:string;cancel?:()=>void}){
 const [busy,setBusy]=useState(false),[error,setError]=useState('');
 async function submit(e:FormEvent<HTMLFormElement>){e.preventDefault();if(busy)return;const d=new FormData(e.currentTarget);setBusy(true);setError('');try{await action(d)}catch(e){setError(message(e))}finally{setBusy(false)}}
 return <form className="com-form" onSubmit={submit}><fieldset disabled={busy}>{children}</fieldset>{error&&<p className="error" role="alert">{error}</p>}<div className="actions"><button className="primary" disabled={busy}>{busy?'Processando…':caption}</button>{cancel&&<button type="button" className="secondary" disabled={busy} onClick={cancel}>Cancelar</button>}</div></form>
}
export function Commercial(){
 const [tab,setTab]=useState<'proposals'|'catalog'|'contracts'>('proposals'),[rev,setRev]=useState(0),[selected,setSelected]=useState<string|null>(null),[creating,setCreating]=useState(false);
 const refresh=()=>setRev(v=>v+1);
 function select(id:string){setSelected(id);setCreating(false);setTab('proposals');refresh()}
 return <div className="com"><div className="ws-heading"><div><p className="kicker">MOZART / COMERCIAL</p><h1>Propostas & contratos</h1><p className="muted">Investimentos, versões e formalização comercial.</p></div><button className="secondary" onClick={refresh}>Atualizar</button></div>
 <nav className="com-tabs" aria-label="Comercial">{([['proposals','Propostas'],['catalog','Catálogo de serviços'],['contracts','Contratos']] as const).map(([k,v])=><button key={k} className={tab===k?'selected':''} onClick={()=>{setTab(k);setSelected(null);setCreating(false)}}>{v}</button>)}</nav>
 {tab==='catalog'&&<CatalogPanel rev={rev} refresh={refresh}/>}
 {tab==='contracts'&&<Contracts rev={rev} refresh={refresh}/>}
 {tab==='proposals'&&<>{selected?<ProposalDetail key={selected} id={selected} rev={rev} refresh={refresh} onSelect={select} close={()=>setSelected(null)} onContract={()=>{setTab('contracts');setSelected(null);refresh()}}/>:<><div className="ws-subheading"><h2>Propostas comerciais</h2><button className="primary" onClick={()=>setCreating(v=>!v)}>{creating?'Fechar cadastro':'+ Nova proposta'}</button></div>{creating&&<ProposalForm rev={rev} onDone={select} cancel={()=>setCreating(false)}/>}<ProposalList rev={rev} select={select}/></>}</>}
 </div>
}
function CatalogPanel({rev,refresh}:{rev:number;refresh:()=>void}){
 const [page,setPage]=useState(0),[editing,setEditing]=useState<Catalog|null>(null),[creating,setCreating]=useState(false);
 const r=useData<Page<Catalog>>('/commercial/catalog?page='+page,rev);
 function changed(){setEditing(null);setCreating(false);refresh()}
 return <section className="panel"><div className="com-heading"><h2>Catálogo de serviços</h2><button className="primary" onClick={()=>{setEditing(null);setCreating(v=>!v)}}>+ Novo serviço</button></div>
 {(creating||editing)&&<Form key={editing?.id??'new'} caption={editing?'Salvar alterações':'Cadastrar serviço'} cancel={()=>{setEditing(null);setCreating(false)}} action={async d=>{const fields={title:str(d,'title'),description:str(d,'description'),price:str(d,'price')};if(editing)await api('/commercial/catalog/'+editing.id+'/update',{fields,active:d.get('active')==='true',version:editing.version});else await api('/commercial/catalog',fields);changed()}}>
 <label>Nome<input name="title" required maxLength={160} defaultValue={editing?.title}/></label><label>Preço base (R$)<input name="price" type="number" min="0" max="9999999999.99" step="0.01" required defaultValue={editing?money(editing.price):''}/></label><label className="com-wide">Descrição<textarea name="description" rows={3} maxLength={1000} defaultValue={editing?.description}/></label>{editing&&<label>Situação<select name="active" defaultValue={String(editing.active)}><option value="true">Ativo</option><option value="false">Inativo</option></select></label>}</Form>}
 <State state={r}/>{r.data?.items.length===0&&<p className="muted">Cadastre os serviços comercializados pela agência.</p>}
 <div className="com-cards">{r.data?.items.map(c=><article className="com-card" key={c.id}><small>{c.active?'Ativo':'Inativo'}</small><h3>{c.title}</h3><p>{c.description}</p><strong>{brl(c.price)}</strong><button className="secondary" onClick={()=>{setCreating(false);setEditing(c)}}>Editar</button></article>)}</div><Pager page={page} more={!!r.data?.hasMore} setPage={setPage}/></section>
}
function ProposalList({rev,select}:{rev:number;select:(id:string)=>void}){
 const [page,setPage]=useState(0);const r=useData<Page<Proposal>>('/commercial/proposals?page='+page,rev);
 return <section className="panel"><State state={r}/>{r.data?.items.length===0&&<p className="muted">Nenhuma proposta nesta página.</p>}<div className="com-cards">{r.data?.items.map(p=><button className="com-card com-click" key={p.id} onClick={()=>select(p.id)}><small>{label(p.status)} · Revisão {p.revision}</small><h3>{p.title}</h3><p>{p.customerName}</p><strong>{brl(p.total)}</strong><small>Validade: {date(p.validUntil)}{p.status==='ISSUED'&&p.validUntil<today()?' · Vencida':''}</small>{p.mailStatus&&<small>{label(p.mailStatus)}</small>}</button>)}</div><Pager page={page} more={!!r.data?.hasMore} setPage={setPage}/></section>
}
type EditableLine={serviceId:string;title:string;quantity:string;unitPrice:string};
function ProposalForm({rev,initial,onDone,cancel}:{rev:number;initial?:Detail;onDone:(id:string)=>void;cancel:()=>void}){
 const p=initial?.proposal;
 const [query,setQuery]=useState(''),[q,setQ]=useState(''),[cp,setCp]=useState(0),[sp,setSp]=useState(0),[pp,setPp]=useState(0),[lp,setLp]=useState(0);
 const [customer,setCustomer]=useState<Customer|null>(p?{id:p.customerId,displayName:p.customerName,email:p.customerEmail,company:''}:null);
 const [project,setProject]=useState(p?.projectId??''),[lead,setLead]=useState(p?.leadId??'');
 const [lines,setLines]=useState<EditableLine[]>(initial?.items.map(l=>({serviceId:l.serviceId,title:l.title,quantity:String(l.quantity),unitPrice:money(l.unitPrice)}))??[]);
 const customers=useData<Page<Customer>>(p?null:'/ops/customers?q='+encodeURIComponent(q)+'&page='+cp,rev);
 const catalog=useData<Page<Catalog>>('/commercial/catalog?page='+sp,rev);
 const projects=useData<Page<Project>>(customer?'/ops/projects?page='+pp:null,rev);
 const leads=useData<Page<Lead>>(customer?'/crm/leads?stage=WON&page='+lp:null,rev);
 function add(c:Catalog){setLines(old=>old.length>=30?old:[...old,{serviceId:c.id,title:c.title,quantity:'1',unitPrice:money(c.price)}])}
 function line(i:number,k:'quantity'|'unitPrice',v:string){setLines(old=>old.map((l,j)=>j===i?{...l,[k]:v}:l))}
 return <section className="panel"><h3>{p?'Nova revisão da proposta':'Elaborar proposta'}</h3><p className="muted">Selecione um cliente e os serviços. Os valores e descontos são conferidos automaticamente.</p>
 {!p&&<div className="com-block"><label>Buscar cliente<input value={query} onChange={e=>setQuery(e.target.value)} maxLength={120}/></label><button className="secondary" type="button" onClick={()=>{setQ(query.trim());setCp(0)}}>Buscar</button><State state={customers}/><div className="com-picker">{customers.data?.items.map(c=><button type="button" key={c.id} className="secondary" onClick={()=>{setCustomer(c);setProject('');setLead('');setPp(0);setLp(0)}}>{c.displayName} · {c.email}</button>)}</div><Pager page={cp} more={!!customers.data?.hasMore} setPage={setCp}/></div>}
 {customer&&<p className="notice">Cliente: {customer.displayName} · {customer.email}</p>}
 {customer&&<div className="com-block"><h3>Vínculos opcionais</h3><p className="muted">Projetos e oportunidades ganhas do cliente, filtrados na página atual.</p><State state={projects}/><label>Projeto<select value={project} onChange={e=>setProject(e.target.value)}><option value="">Sem projeto</option>{project&&!projects.data?.items.some(x=>x.id===project)&&<option value={project}>Projeto selecionado</option>}{projects.data?.items.filter(x=>x.customerId===customer.id).map(x=><option key={x.id} value={x.id}>{x.title}</option>)}</select></label><Pager page={pp} more={!!projects.data?.hasMore} setPage={setPp}/><State state={leads}/><label>Oportunidade ganha<select value={lead} onChange={e=>setLead(e.target.value)}><option value="">Sem oportunidade</option>{lead&&!leads.data?.items.some(x=>x.id===lead)&&<option value={lead}>Oportunidade selecionada</option>}{leads.data?.items.filter(x=>x.customerId===customer.id).map(x=><option key={x.id} value={x.id}>{x.displayName}</option>)}</select></label><Pager page={lp} more={!!leads.data?.hasMore} setPage={setLp}/></div>}
 <div className="com-block"><h3>Adicionar serviços</h3><State state={catalog}/><div className="com-picker">{catalog.data?.items.filter(c=>c.active).map(c=><button type="button" className="secondary" key={c.id} disabled={lines.length>=30} onClick={()=>add(c)}>+ {c.title} · {brl(c.price)}</button>)}</div>{catalog.data?.items.length===0&&<p className="muted">Cadastre serviços na aba Catálogo.</p>}<Pager page={sp} more={!!catalog.data?.hasMore} setPage={setSp}/></div>
 <Form caption={p?'Criar revisão':'Criar rascunho'} cancel={cancel} action={async d=>{if(!customer||!lines.length)throw new ApiError(400,'Selecione cliente e serviços.');const fields={customerId:customer.id,projectId:project||null,leadId:lead||null,title:str(d,'title'),terms:str(d,'terms'),validUntil:str(d,'validUntil'),discount:str(d,'discount'),items:lines.map(l=>({serviceId:l.serviceId,quantity:Number(l.quantity),unitPrice:l.unitPrice}))};const r=p?await api<{id:string}>('/commercial/proposals/'+p.id+'/revision',{fields,version:p.version}):await api<{id:string}>('/commercial/proposals',fields);onDone(r.id)}}>
 <label className="com-wide">Título<input name="title" required maxLength={160} defaultValue={p?.title}/></label><label>Validade<input type="date" name="validUntil" min={today()} required defaultValue={p?.validUntil&&p.validUntil>=today()?p.validUntil:today()}/></label><label>Desconto absoluto (R$)<input name="discount" type="number" step="0.01" min="0" max="999999999999.99" required defaultValue={p?money(p.discount):'0.00'}/></label>
 <label className="com-wide">Escopo e condições<textarea name="terms" rows={5} maxLength={3000} defaultValue={p?.terms}/></label>
 <div className="com-wide"><h3>Itens da proposta ({lines.length}/30)</h3>{lines.map((l,i)=><div className="com-line" key={i}><strong>{l.title}</strong><label>Quantidade<input type="number" required min="1" max="1000" step="1" value={l.quantity} onChange={e=>line(i,'quantity',e.target.value)}/></label><label>Preço unitário (R$)<input type="number" min="0" max="9999999999.99" step="0.01" required value={l.unitPrice} onChange={e=>line(i,'unitPrice',e.target.value)}/></label><button className="secondary" type="button" onClick={()=>setLines(old=>old.filter((_,j)=>j!==i))}>Remover</button></div>)}</div>{(!customer||!lines.length)&&<p className="muted com-wide">Selecione cliente e pelo menos um serviço antes de salvar.</p>}</Form></section>
}
function ProposalDetail({id,rev,refresh,onSelect,close,onContract}:{id:string;rev:number;refresh:()=>void;onSelect:(id:string)=>void;close:()=>void;onContract:()=>void}){
 const r=useData<Detail>('/commercial/proposals/'+id,rev),[mode,setMode]=useState<'revision'|'decision'|'send'|'contract'|'share'|null>(null),[decision,setDecision]=useState(''),[notice,setNotice]=useState(''),[hp,setHp]=useState(0);
 const history=useData<Page<Event>>('/commercial/proposals/'+id+'/history?page='+hp,rev);
 const d=r.data,p=d?.proposal;
 function changed(){setMode(null);refresh()}
 if(!p||!d)return <section className="panel"><button className="secondary" onClick={close}>Voltar</button><State state={r}/></section>;
 const valid=p.validUntil>=today(),reserved=p.mailStatus==='RESERVED',revisable=['DRAFT','ISSUED','REJECTED'].includes(p.status)&&!reserved;
 function choose(s:string){setDecision(s);setMode('decision')}
 return <><section className="panel"><div className="com-heading"><div><p className="kicker">PROPOSTA / REVISÃO {p.revision}</p><h2>{p.title}</h2></div><button className="secondary" onClick={close}>Voltar</button></div><p className="muted">{p.customerName} · {p.customerEmail} · {label(p.status)}{!valid&&p.status==='ISSUED'?' · Vencida':''}</p><p>Validade: {date(p.validUntil)}</p>
 <div className="com-totals"><div><small>Subtotal</small><strong>{brl(p.subtotal)}</strong></div><div><small>Desconto</small><strong>{brl(p.discount)}</strong></div><div><small>Investimento total</small><strong>{brl(p.total)}</strong></div></div>
 <div className="com-table"><table><thead><tr><th>Serviço</th><th>Qtd.</th><th>Unitário</th></tr></thead><tbody>{d.items.map((l,i)=><tr key={i}><td>{l.title}</td><td>{l.quantity}</td><td>{brl(l.unitPrice)}</td></tr>)}</tbody></table></div><h3>Escopo e condições</h3><p className="com-text">{p.terms||'Não informadas.'}</p>{p.decisionNote&&<p className="com-text">Registro: {p.decisionNote}</p>}{p.mailStatus&&!notice&&<p className="notice">{p.mailStatus==='SUBMITTED'?'Proposta enviada. O recebimento ainda não foi confirmado.':p.mailStatus==='RESERVED'?'Envio em processamento.':'Não foi possível confirmar o envio. Verifique antes de reenviar.'}</p>}{notice&&<p className="notice" role="status">{notice}</p>}
 <div className="actions"><a className="secondary" href={'/api/v1/commercial/proposals/'+id+'/pdf'} download>Baixar PDF</a>{p.status==='ISSUED'&&valid&&!reserved&&<button className="secondary" onClick={()=>setMode('share')}>PDF com aceite online</button>}{revisable&&<button className="secondary" onClick={()=>setMode('revision')}>Nova revisão</button>}{p.status==='DRAFT'&&valid&&!reserved&&<button className="primary" onClick={()=>choose('ISSUED')}>Emitir proposta</button>}{p.status==='ISSUED'&&valid&&!p.mailStatus&&<button className="primary" onClick={()=>setMode('send')}>Enviar PDF por e-mail</button>}{p.status==='ISSUED'&&!reserved&&<>{valid&&<button className="secondary" onClick={()=>choose('ACCEPTED')}>Registrar aceite</button>}<button className="secondary" onClick={()=>choose('REJECTED')}>Registrar recusa</button></>}{revisable&&<button className="secondary" onClick={()=>choose('VOID')}>Cancelar proposta</button>}{p.status==='ACCEPTED'&&<button className="primary" onClick={()=>setMode('contract')}>Criar contrato</button>}</div>
 {mode==='decision'&&<Form caption={'Confirmar: '+label(decision)} cancel={()=>setMode(null)} action={async f=>{await api('/commercial/proposals/'+id+'/decision',{status:decision,note:str(f,'note'),version:p.version});changed()}}><p className="muted com-wide">{decision==='ACCEPTED'?'Registre a evidência externa do aceite. Isto não equivale a assinatura eletrônica.':'Confirme a transição da proposta.'}</p><label className="com-wide">Observação / evidência<textarea name="note" maxLength={1000} required={decision!=='ISSUED'} rows={3}/></label></Form>}
 {mode==='share'&&<Form caption="Gerar PDF com aceite" cancel={()=>setMode(null)} action={async()=>{const r=await api<{url:string;pdfBase64:string}>('/commercial/proposals/'+id+'/share',{version:p.version});const bytes=Uint8Array.from(atob(r.pdfBase64),c=>c.charCodeAt(0));const objectUrl=URL.createObjectURL(new Blob([bytes],{type:'application/pdf'}));const a=document.createElement('a');a.href=objectUrl;a.download='mozart-proposta-'+id+'.pdf';document.body.appendChild(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(objectUrl),30000);setNotice('PDF gerado com botão de aceite. Compartilhe apenas com o cliente.');changed()}}><p className="muted com-wide">O documento terá um link individual para o cliente revisar e confirmar sua decisão.</p></Form>}
 {mode==='send'&&<Form caption="Enviar proposta" cancel={()=>setMode(null)} action={async()=>{const result=await api<{status:string}>('/commercial/proposals/'+id+'/send',{version:p.version},60000);setNotice(result.status==='SUBMITTED'?'Proposta enviada. O recebimento ainda não foi confirmado.':'Não foi possível confirmar o envio. Verifique antes de reenviar.');changed()}}><p className="muted com-wide">O PDF será enviado para {p.customerEmail}. Verifique o destinatário e confirme. </p></Form>}
 {mode==='contract'&&<ContractDraftForm proposal={p} onDone={onContract} cancel={()=>setMode(null)}/>} 
 </section>{mode==='revision'&&<ProposalForm rev={rev} initial={d} onDone={onSelect} cancel={()=>setMode(null)}/>}
 <section className="panel"><h3>Histórico da revisão</h3><State state={history}/>{history.data?.items.map(e=><article key={e.id} className="com-event"><small>{new Date(e.occurredAt).toLocaleString('pt-BR')} · {e.actorName}</small><strong>{label(e.action)}</strong><p>{historyDetail(e)}</p></article>)}<Pager page={hp} more={!!history.data?.hasMore} setPage={setHp}/></section></>
}
type ContractDraft={header:string;clauses:string;maxClausesLength:number;scopeByReference:boolean};
function ContractDraftForm({proposal:p,onDone,cancel}:{proposal:Proposal;onDone:()=>void;cancel:()=>void}){
 const [draft,setDraft]=useState<ContractDraft|null>(null),[dates,setDates]=useState({startOn:today(),endOn:''}),[clauses,setClauses]=useState('');
 return <section className="com-block com-draft">
 <div className="com-heading"><h3>Minuta de contrato</h3><small>{draft?'2 de 2 · Revisão':'1 de 2 · Vigência'}</small></div>
 <p className="muted">A identificação comercial é preenchida com os dados da proposta aceita. Escolha a vigência e revise as condições antes de salvar.</p>
 <div className="com-draft-summary"><div><small>Cliente</small><strong>{p.customerName}</strong><span>{p.customerEmail}</span></div><div><small>Valor contratado</small><strong>{brl(p.total)}</strong><span>Revisão {p.revision}</span></div></div>
 {!draft?<Form caption="Gerar termos automaticamente" cancel={cancel} action={async f=>{
  const nextDates={startOn:str(f,'startOn'),endOn:str(f,'endOn')};
  const result=await api<ContractDraft>('/commercial/proposals/'+p.id+'/contract-draft',nextDates);
  setDates(nextDates);setClauses(result.clauses);setDraft(result);
 }}>
 <label>Início da vigência<input name="startOn" type="date" required defaultValue={dates.startOn}/></label>
 <label>Fim da vigência<input name="endOn" type="date" required defaultValue={dates.endOn}/></label>
 </Form>:<>
 <div className="com-draft-preview"><small>Identificação comercial · preenchimento automático</small><p className="com-text">{draft.header}</p></div>
 {draft.scopeByReference&&<p className="notice">O escopo completo consta na proposta aceita. Anexe essa revisão ao contrato antes de formalizar.</p>}
 <Form caption="Salvar minuta de contrato" cancel={cancel} action={async f=>{
  await api('/commercial/contracts/generated',{proposalId:p.id,title:str(f,'title'),clauses,...dates});onDone();
 }}>
 <label className="com-wide">Título<input name="title" required maxLength={160} defaultValue={p.title}/></label>
 <label className="com-wide">Cláusulas contratuais<textarea name="clauses" required maxLength={draft.maxClausesLength} rows={18} value={clauses} onChange={e=>setClauses(e.target.value)}/><small>{clauses.length.toLocaleString('pt-BR')} / {draft.maxClausesLength.toLocaleString('pt-BR')} caracteres</small></label>
 <p className="muted com-wide">Revise a identificação jurídica das partes, as condições de pagamento e as cláusulas específicas. O texto é uma minuta editável, não uma assinatura ou contrato já formalizado.</p>
 <div className="com-wide"><button className="secondary" type="button" onClick={()=>{setDraft(null);setClauses('')}}>Descartar texto e alterar vigência</button></div>
 </Form></>}
 </section>
}
function Contracts({rev,refresh}:{rev:number;refresh:()=>void}){
 const [page,setPage]=useState(0),[selected,setSelected]=useState<Contract|null>(null);
 const r=useData<Page<Contract>>('/commercial/contracts?page='+page,rev);
 return <section className="panel"><h2>Contratos</h2><p className="muted">Minutas e vigência. O valor é herdado da proposta aceita. Nenhuma cobrança é criada nesta etapa.</p><State state={r}/>{r.data?.items.length===0&&<p className="muted">Crie um contrato a partir de uma proposta aceita.</p>}
 <div className="com-cards">{r.data?.items.map(c=><button className="com-card com-click" key={c.id} onClick={()=>setSelected(c)}><small>{label(c.status)}{c.status==='ACTIVE'&&c.endOn<today()?' · Vigência vencida':''}</small><h3>{c.title}</h3><strong>{brl(c.amount)}</strong><small>{date(c.startOn)} — {date(c.endOn)}</small></button>)}</div><Pager page={page} more={!!r.data?.hasMore} setPage={setPage}/>
 {selected&&<section className="com-block" key={selected.id+':'+selected.version}><div className="com-heading"><h3>{selected.title}</h3><button className="secondary" onClick={()=>setSelected(null)}>Fechar</button></div><p className="com-text">{selected.terms}</p><small>Proposta: {selected.proposalId}</small><p>Valor: {brl(selected.amount)} · {label(selected.status)}</p>{selected.evidence&&<p className="com-text">Última evidência: {selected.evidence}</p>}{['DRAFT','ACTIVE'].includes(selected.status)&&<Form caption="Registrar alteração contratual" action={async d=>{await api('/commercial/contracts/'+selected.id+'/state',{status:str(d,'status'),evidence:str(d,'evidence'),version:selected.version});setSelected(null);refresh()}}><label>Situação<select name="status">{selected.status==='DRAFT'?<option value="ACTIVE">Ativar — assinatura externa registrada</option>:<option value="ENDED">Encerrar</option>}<option value="CANCELLED">Cancelar</option></select></label><label className="com-wide">Evidência / motivo<textarea name="evidence" required maxLength={1000} rows={3}/></label></Form>}</section>}
 </section>
}
