import {useEffect,useState,useRef,type FormEvent,type ReactNode} from 'react';
import {api,message, type Page} from '../api';
import './finance.css';

type Category={id:string;direction:'IN'|'OUT';title:string};
type Entry={id:string;direction:'IN'|'OUT';categoryId:string;categoryName:string;title:string;amount:number;dueOn:string;customerId:string|null;customerName:string|null;projectId:string|null;projectName:string|null;contractId:string|null;installment:number|null;state:string;version:number};
type Summary={received:number;paid:number;net:number;openingNet:number;closingNet:number;receivable:number;payable:number;overdueReceivable:number;overduePayable:number};
type ResultLine={id:string|null;name:string;received:number;paid:number;net:number};
type Day={date:string;received:number;paid:number;net:number};
type Contract={id:string;title:string;customerName:string;amount:number;startOn:string;endOn:string;scheduled:boolean};
type Event={id:string;action:string;detail:string;actorName:string;createdAt:string};
type Customer={id:string;displayName:string;email:string};
type Project={id:string;customerId:string;title:string};
const brl=(n:number)=>n.toLocaleString('pt-BR',{style:'currency',currency:'BRL'});
const today=()=>new Date().toLocaleDateString('sv-SE',{timeZone:'America/Sao_Paulo'});
const date=(s:string)=>s.split('-').reverse().join('/');
const str=(d:FormData,k:string)=>String(d.get(k)??'');
const names:Record<string,string>={OPEN:'Em aberto',SETTLED:'Liquidado',CANCELLED:'Cancelado',OVERDUE:'Vencido',CREATED:'Lançamento criado',REVERSED:'Estorno registrado'};
function useData<T>(path:string|null,rev:number){
 const key=(path??'')+'|'+rev;
 const [s,set]=useState<{key:string;data:T|null;error:string;loading:boolean}>({key:'',data:null,error:'',loading:!!path});
 useEffect(()=>{let live=true;if(path)api<T>(path).then(data=>{if(live)set({key,data,error:'',loading:false})}).catch(e=>{if(live)set({key,data:null,error:message(e),loading:false})});return()=>{live=false}},[path,key]);
 return s.key===key?s:{key,data:null,error:'',loading:!!path};
}
function State({s}:{s:{error:string;loading:boolean}}){return <>{s.loading&&<p className="muted" role="status">Carregando…</p>}{s.error&&<p className="error" role="alert">{s.error}</p>}</>}
function Pager({page,more,setPage}:{page:number;more:boolean;setPage:(p:number)=>void}){return <div className="pagination"><button className="secondary" disabled={!page} onClick={()=>setPage(page-1)}>Anterior</button><span>Página {page+1}</span><button className="secondary" disabled={!more} onClick={()=>setPage(page+1)}>Próxima</button></div>}
function Form({action,children,caption='Salvar',cancel}:{action:(d:FormData)=>Promise<void>;children:ReactNode;caption?:string;cancel?:()=>void}){
 const [busy,setBusy]=useState(false),[error,setError]=useState('');const active=useRef(false);
 async function submit(e:FormEvent<HTMLFormElement>){e.preventDefault();if(active.current)return;const d=new FormData(e.currentTarget);active.current=true;setBusy(true);setError('');try{await action(d)}catch(e){setError(message(e))}finally{active.current=false;setBusy(false)}}
 return <form className="fin-form" onSubmit={submit}><fieldset disabled={busy}>{children}</fieldset>{error&&<p className="error" role="alert">{error}</p>}<div className="actions"><button className="primary" disabled={busy}>{busy?'Registrando…':caption}</button>{cancel&&<button type="button" className="secondary" disabled={busy} onClick={cancel}>Cancelar</button>}</div></form>
}
export function Finance(){
 const [tab,setTab]=useState('overview'),[rev,setRev]=useState(0);const refresh=()=>setRev(v=>v+1);
 return <div className="fin"><div className="ws-heading"><div><p className="kicker">MOZART / FINANÇAS</p><h1>Gestão financeira</h1><p className="muted">Receitas, despesas e compromissos da agência.</p></div><button className="secondary" onClick={refresh}>Atualizar</button></div>
 <nav className="fin-tabs" aria-label="Financeiro">{[['overview','Visão financeira'],['IN','A receber'],['OUT','A pagar'],['contracts','Parcelamentos'],['categories','Categorias'],['results','Resultados por cliente e projeto']].map(([k,l])=><button key={k} className={tab===k?'selected':''} aria-current={tab===k?'page':undefined} onClick={()=>setTab(k)}>{l}</button>)}</nav>
 {tab==='overview'&&<Overview rev={rev}/>}{(tab==='IN'||tab==='OUT')&&<Entries key={tab} direction={tab} rev={rev} refresh={refresh}/>}{tab==='contracts'&&<Contracts rev={rev} refresh={refresh}/>}{tab==='categories'&&<Categories rev={rev} refresh={refresh}/>}{tab==='results'&&<Results rev={rev}/>}</div>
}
function Overview({rev}:{rev:number}){
 const [range,setRange]=useState({from:today().slice(0,7)+'-01',to:today()});
 const query='?from='+range.from+'&to='+range.to;
 const r=useData<Summary>('/finance/summary'+query,rev),cash=useData<Day[]>('/finance/cash-flow'+query,rev);
 const m=r.data,days=cash.data??[];
 const max=Math.max(1,...days.map(d=>Math.max(Math.abs(d.received),Math.abs(d.paid))));
 return <><section className="panel"><h2>Fluxo de caixa realizado</h2><Form caption="Aplicar período" action={async d=>{setRange({from:str(d,'from'),to:str(d,'to')})}}><label>De<input type="date" name="from" required defaultValue={range.from}/></label><label>Até<input type="date" name="to" required defaultValue={range.to}/></label></Form><State s={r}/>
 {m&&<><div className="fin-metrics">{[['Recebimentos líquidos',m.received],['Pagamentos líquidos',m.paid],['Resultado do período',m.net],['Movimentação anterior',m.openingNet],['Resultado acumulado',m.closingNet]].map(([k,v])=><article className="ws-metric" key={k}><span>{k}</span><strong>{brl(Number(v))}</strong></article>)}</div><p className="muted">Valores das movimentações registradas, descontados os estornos. O acumulado não representa saldo bancário.</p></>}</section>
 {m&&<section className="panel"><h2>Compromissos em aberto hoje</h2><div className="fin-metrics">{[['A receber',m.receivable],['A pagar',m.payable],['Recebimentos vencidos',m.overdueReceivable],['Pagamentos vencidos',m.overduePayable]].map(([k,v])=><article className="ws-metric" key={k}><span>{k}</span><strong>{brl(Number(v))}</strong></article>)}</div></section>}
 <section className="panel"><h2>Movimentação diária</h2><State s={cash}/>{cash.data?.length===0&&<p className="muted">Nenhuma movimentação registrada no período.</p>}<div className="fin-chart">{days.map(d=><div className="fin-day" key={d.date}><small>{date(d.date)}</small><div className="fin-bars"><div className="fin-bar in" style={{width:Math.abs(d.received)/max*100+'%'}}/><div className="fin-bar out" style={{width:Math.abs(d.paid)/max*100+'%'}}/></div><span>{brl(d.net)}</span></div>)}</div>
 <div className="fin-table"><table><thead><tr><th>Data</th><th>Recebido</th><th>Pago</th><th>Resultado</th></tr></thead><tbody>{days.map(d=><tr key={d.date}><td>{date(d.date)}</td><td>{brl(d.received)}</td><td>{brl(d.paid)}</td><td>{brl(d.net)}</td></tr>)}</tbody></table></div></section></>
}
function Entries({direction,rev,refresh}:{direction:'IN'|'OUT';rev:number;refresh:()=>void}){
 const [state,setState]=useState('OPEN'),[page,setPage]=useState(0),[create,setCreate]=useState(false),[selected,setSelected]=useState<Entry|null>(null);
 const r=useData<Page<Entry>>('/finance/entries?direction='+direction+'&state='+state+'&page='+page,rev);
 const cat=useData<Category[]>('/finance/categories',rev);
 function changed(){setSelected(null);setCreate(false);setPage(0);refresh()}
 return <><section className="panel"><div className="fin-heading"><h2>{direction==='IN'?'Contas a receber':'Contas a pagar'}</h2><button className="primary" onClick={()=>{setSelected(null);setCreate(v=>!v)}}>+ Novo lançamento</button></div>
 {create&&<NewEntry direction={direction} rev={rev} categories={cat.data?.filter(c=>c.direction===direction)??[]} onDone={changed} cancel={()=>setCreate(false)}/>}
 <label className="fin-filter">Situação<select value={state} onChange={e=>{setState(e.target.value);setPage(0);setSelected(null)}}><option value="">Todas</option><option value="OPEN">Em aberto</option><option value="OVERDUE">Vencidas</option><option value="SETTLED">Liquidadas</option><option value="CANCELLED">Canceladas</option></select></label><State s={r}/><State s={cat}/>
 {r.data?.items.length===0&&<p className="muted">Nenhum lançamento encontrado.</p>}<div className="fin-table"><table><thead><tr><th>Descrição</th><th>Vencimento</th><th>Valor</th><th>Situação</th><th/></tr></thead><tbody>{r.data?.items.map(e=><tr key={e.id}><td><strong>{e.title}</strong><small>{e.categoryName}{e.customerName?' · '+e.customerName:''}</small></td><td>{date(e.dueOn)}</td><td>{brl(e.amount)}</td><td className={e.state==='OPEN'&&e.dueOn<today()?'fin-late':''}>{e.state==='OPEN'&&e.dueOn<today()?'Vencido':names[e.state]}</td><td><button className="secondary" onClick={()=>{setCreate(false);setSelected(e)}}>Detalhes</button></td></tr>)}</tbody></table></div><Pager page={page} more={!!r.data?.hasMore} setPage={setPage}/></section>
 {selected&&<EntryDetail key={selected.id+':'+selected.version} entry={selected} rev={rev} done={changed} close={()=>setSelected(null)}/>}</>
}
function NewEntry({direction,rev,categories,onDone,cancel}:{direction:'IN'|'OUT';rev:number;categories:Category[];onDone:()=>void;cancel:()=>void}){
 const request=useRef(crypto.randomUUID());const [customer,setCustomer]=useState<Customer|null>(null),[query,setQuery]=useState(''),[q,setQ]=useState(''),[cp,setCp]=useState(0),[pp,setPp]=useState(0),[project,setProject]=useState('');
 const cs=useData<Page<Customer>>('/ops/customers?q='+encodeURIComponent(q)+'&page='+cp,rev),ps=useData<Page<Project>>(customer?'/ops/projects?page='+pp:null,rev);
 return <div className="fin-block"><h3>{direction==='IN'?'Nova receita':'Nova despesa'}</h3><p className="muted">Vínculo opcional com cliente e projeto.</p><label>Buscar cliente<input value={query} onChange={e=>setQuery(e.target.value)} maxLength={120}/></label><div className="actions"><button className="secondary" onClick={()=>{setQ(query.trim());setCp(0)}}>Buscar</button><button className="secondary" onClick={()=>{setCustomer(null);setProject('')}}>Sem vínculo</button></div><State s={cs}/><div className="fin-picker">{cs.data?.items.map(c=><button key={c.id} className="secondary" onClick={()=>{setCustomer(c);setProject('');setPp(0)}}>{c.displayName}</button>)}</div><Pager page={cp} more={!!cs.data?.hasMore} setPage={setCp}/>
 {customer&&<><p>Cliente: {customer.displayName}</p><State s={ps}/><label>Projeto<select value={project} onChange={e=>setProject(e.target.value)}><option value="">Sem projeto</option>{project&&!ps.data?.items.some(p=>p.id===project)&&<option value={project}>Projeto selecionado</option>}{ps.data?.items.filter(p=>p.customerId===customer.id).map(p=><option key={p.id} value={p.id}>{p.title}</option>)}</select></label><Pager page={pp} more={!!ps.data?.hasMore} setPage={setPp}/></>}
 <Form caption="Registrar lançamento" cancel={cancel} action={async d=>{await api('/finance/entries',{requestId:request.current,direction,categoryId:str(d,'category'),title:str(d,'title'),amount:str(d,'amount'),dueOn:str(d,'due'),customerId:customer?.id??null,projectId:project||null});onDone()}}><label className="fin-wide">Descrição<input name="title" required maxLength={180}/></label><label>Categoria<select name="category" required><option value="">Selecione</option>{categories.map(c=><option key={c.id} value={c.id}>{c.title}</option>)}</select></label><label>Valor (R$)<input type="number" name="amount" min=".01" max="999999999999.99" step=".01" required/></label><label>Vencimento<input type="date" name="due" required defaultValue={today()}/></label></Form></div>
}
function EntryDetail({entry:e,rev,done,close}:{entry:Entry;rev:number;done:()=>void;close:()=>void}){
 const [mode,setMode]=useState(''),[page,setPage]=useState(0);const h=useData<Page<Event>>('/finance/entries/'+e.id+'/history?page='+page,rev);
 return <section className="panel"><div className="fin-heading"><h2>{e.title}</h2><button className="secondary" onClick={close}>Fechar</button></div><p className="muted">{e.categoryName} · {names[e.state]} · Vencimento {date(e.dueOn)}</p><strong className="fin-amount">{brl(e.amount)}</strong>{e.customerName&&<p>Cliente: {e.customerName}</p>}{e.projectName&&<p>Projeto: {e.projectName}</p>}
 <div className="actions">{e.state==='OPEN'&&<><button className="primary" onClick={()=>setMode('settle')}>{e.direction==='IN'?'Registrar recebimento':'Registrar pagamento'}</button><button className="secondary" onClick={()=>setMode('cancel')}>Cancelar lançamento</button></>}{e.state==='SETTLED'&&<button className="secondary" onClick={()=>setMode('reverse')}>Registrar estorno</button>}</div>
 {mode&&<Form key={mode} caption="Confirmar registro" cancel={()=>setMode('')} action={async d=>{const payload=mode==='settle'?{version:e.version,occurredOn:str(d,'date'),method:str(d,'method'),reference:str(d,'reason')}:mode==='reverse'?{version:e.version,occurredOn:str(d,'date'),reason:str(d,'reason')}:{version:e.version,reason:str(d,'reason')};await api('/finance/entries/'+e.id+'/'+mode,payload);done()}}>
 <p className="muted fin-wide">{mode==='settle'?'Confirme que o valor integral já foi movimentado. Esta operação apenas registra o pagamento.':mode==='reverse'?'Confirme a correção ou devolução efetivamente realizada. O lançamento voltará a ficar em aberto.':'O lançamento será cancelado e o histórico preservado.'}</p>
 {mode!=='cancel'&&<label>Data da movimentação<input type="date" name="date" defaultValue={today()} max={today()} required/></label>}
 {mode==='settle'&&<label>Forma de pagamento<select name="method">{[['PIX','Pix'],['TRANSFER','Transferência'],['CARD','Cartão'],['CASH','Dinheiro'],['BOLETO','Boleto'],['OTHER','Outros']].map(([k,v])=><option key={k} value={k}>{v}</option>)}</select></label>}
 <label className="fin-wide">{mode==='settle'?'Referência ou comprovante':'Motivo'}<textarea name="reason" required maxLength={180} rows={2}/></label></Form>}
 <h3>Histórico de movimentações</h3><State s={h}/>{h.data?.items.map(x=><article key={x.id} className="fin-event"><small>{new Date(x.createdAt).toLocaleString('pt-BR')} · {x.actorName}</small><strong>{names[x.action]??'Atualização registrada'}</strong><p>{x.detail}</p></article>)}<Pager page={page} more={!!h.data?.hasMore} setPage={setPage}/></section>
}
function Contracts({rev,refresh}:{rev:number;refresh:()=>void}){
 const [page,setPage]=useState(0),[selected,setSelected]=useState<Contract|null>(null);const r=useData<Page<Contract>>('/finance/contracts?page='+page,rev);
 return <section className="panel"><h2>Parcelamento de contratos</h2><p className="muted">Transforme um contrato ativo em contas a receber mensais. O valor integral será distribuído sem diferença de centavos.</p><State s={r}/>{r.data?.items.length===0&&<p className="muted">Nenhum contrato ativo nesta página.</p>}
 <div className="fin-cards">{r.data?.items.map(c=><article className="fin-card" key={c.id}><small>{c.customerName}</small><h3>{c.title}</h3><strong>{brl(c.amount)}</strong><p>{c.scheduled?'Parcelamento registrado':'Aguardando parcelamento'}</p><button className="secondary" disabled={c.scheduled} onClick={()=>setSelected(c)}>Gerar parcelas</button></article>)}</div><Pager page={page} more={!!r.data?.hasMore} setPage={setPage}/>
 {selected&&<div className="fin-block" key={selected.id}><h3>{selected.title}</h3><p>Valor contratado: {brl(selected.amount)}</p><Form caption="Confirmar parcelamento" cancel={()=>setSelected(null)} action={async d=>{await api('/finance/contracts/'+selected.id+'/schedule',{installments:Number(d.get('count')),firstDue:str(d,'first')});setSelected(null);refresh()}}><label>Quantidade de parcelas<input type="number" name="count" min="1" max="60" step="1" required defaultValue={1}/></label><label>Primeiro vencimento<input type="date" name="first" required defaultValue={today()}/></label><p className="muted fin-wide">As parcelas são mensais. Esta programação não realiza cobranças automáticas.</p></Form></div>}</section>
}
function Categories({rev,refresh}:{rev:number;refresh:()=>void}){
 const r=useData<Category[]>('/finance/categories',rev);const [open,setOpen]=useState(false);
 return <section className="panel"><div className="fin-heading"><h2>Categorias financeiras</h2><button className="primary" onClick={()=>setOpen(v=>!v)}>+ Nova categoria</button></div>{open&&<Form caption="Cadastrar categoria" cancel={()=>setOpen(false)} action={async d=>{await api('/finance/categories',{title:str(d,'title'),direction:str(d,'direction')});setOpen(false);refresh()}}><label>Nome<input name="title" required maxLength={100}/></label><label>Tipo<select name="direction"><option value="IN">Receita</option><option value="OUT">Despesa</option></select></label></Form>}<State s={r}/><div className="fin-cards">{r.data?.map(c=><article className="fin-card" key={c.id}><small>{c.direction==='IN'?'Receita':'Despesa'}</small><strong>{c.title}</strong></article>)}</div></section>
}

function Results({rev}:{rev:number}){
 const [group,setGroup]=useState('customer'),[page,setPage]=useState(0),[range,setRange]=useState({from:today().slice(0,7)+'-01',to:today()});
 const r=useData<Page<ResultLine>>('/finance/results?group='+group+'&from='+range.from+'&to='+range.to+'&page='+page,rev);
 return <section className="panel"><h2>Resultado financeiro por vínculo</h2><p className="muted">Recebimentos menos despesas registradas e vinculadas no período. Não inclui custos indiretos não alocados nem representa lucro contábil.</p>
 <Form caption="Aplicar período" action={async d=>{setRange({from:str(d,'from'),to:str(d,'to')});setPage(0)}}><label>De<input type="date" name="from" required defaultValue={range.from}/></label><label>Até<input type="date" name="to" required defaultValue={range.to}/></label></Form>
 <label className="fin-filter">Agrupar por<select value={group} onChange={e=>{setGroup(e.target.value);setPage(0)}}><option value="customer">Cliente</option><option value="project">Projeto</option></select></label><State s={r}/>{r.data?.items.length===0&&<p className="muted">Nenhuma movimentação no período.</p>}
 <div className="fin-table"><table><thead><tr><th>{group==='customer'?'Cliente':'Projeto'}</th><th>Recebimentos</th><th>Despesas</th><th>Resultado</th></tr></thead><tbody>{r.data?.items.map(x=><tr key={x.id??'unlinked'}><td>{x.name}</td><td>{brl(x.received)}</td><td>{brl(x.paid)}</td><td>{brl(x.net)}</td></tr>)}</tbody></table></div><Pager page={page} more={!!r.data?.hasMore} setPage={setPage}/></section>
}
