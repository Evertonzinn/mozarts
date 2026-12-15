import {useEffect,useState,type FormEvent} from 'react';
import {createRoot} from 'react-dom/client';
import {api,ApiError} from '../access/api';
import './proposal.css';
type Proposal={title:string;revision:number;terms:string;validUntil:string;subtotal:number;discount:number;total:number;items:{title:string;quantity:number;unitPrice:number}[]};
const token=window.location.hash.slice(1);
if(token)history.replaceState(null,'',window.location.pathname);
const brl=(n:number)=>n.toLocaleString('pt-BR',{style:'currency',currency:'BRL'});
function App(){
 const [proposal,setProposal]=useState<Proposal|null>(null),[loading,setLoading]=useState(true),[busy,setBusy]=useState(false),[error,setError]=useState(''),[accepted,setAccepted]=useState(false);
 useEffect(()=>{let live=true;if(!/^[A-Za-z0-9_-]{43}$/.test(token)){setLoading(false);setError('Abra o link original da sua proposta.');return}
 api<Proposal>('/public/proposal/view',{token}).then(p=>{if(live)setProposal(p)}).catch(()=>{if(live)setError('Esta proposta está indisponível, vencida ou já foi respondida. Entre em contato com a MozArt.')}).finally(()=>{if(live)setLoading(false)});
 return()=>{live=false}},[]);
 async function submit(e:FormEvent<HTMLFormElement>){e.preventDefault();if(busy)return;const d=new FormData(e.currentTarget);setBusy(true);setError('');
 try{await api<void>('/public/proposal/accept',{token,name:String(d.get('name')??''),consent:d.get('consent')==='yes'});setAccepted(true);setProposal(null)}
 catch(e){setError(e instanceof ApiError&&e.status===404?'Esta proposta não está mais disponível para aceite.':'Não foi possível confirmar sua decisão. Entre em contato com a MozArt antes de tentar novamente.')}
 finally{setBusy(false)}}
 return <main><header><img src="/brand/emblem.svg" alt="" width="56" height="56"/><div><span className="brand">MozArt</span><p>DESIGN · PUBLICIDADE · ESTRATÉGIA</p></div></header><section className="intro"><p className="eyebrow">EXPERIÊNCIA COMERCIAL</p><h1>{accepted?'Obrigado pelo seu aceite.':'Sua proposta, nosso compromisso.'}</h1><p>{accepted?'Nossa equipe recebeu seu aceite e dará continuidade ao atendimento.':'Confira os detalhes e confirme sua decisão quando estiver pronto.'}</p></section>
 {loading&&<section role="status">Carregando sua proposta…</section>}{error&&<section className="error" role="alert">{error}</section>}
 {accepted&&<section className="success" role="status"><h2>Aceite registrado com sucesso</h2><p>Não é necessário enviar outra confirmação. A formalização contratual será tratada pela equipe.</p></section>}
 {proposal&&!accepted&&<><section><p className="eyebrow">PROPOSTA · REVISÃO {proposal.revision}</p><h2>{proposal.title}</h2><p>Válida até {proposal.validUntil.split('-').reverse().join('/')}</p><div className="table"><table><thead><tr><th>Serviço</th><th>Qtd.</th><th>Unitário</th></tr></thead><tbody>{proposal.items.map((i,n)=><tr key={n}><td>{i.title}</td><td>{i.quantity}</td><td>{brl(i.unitPrice)}</td></tr>)}</tbody></table></div><div className="totals"><p>Subtotal <strong>{brl(proposal.subtotal)}</strong></p><p>Desconto <strong>{brl(proposal.discount)}</strong></p><p className="total">Investimento <strong>{brl(proposal.total)}</strong></p></div><h3>Escopo e condições</h3><p className="terms">{proposal.terms||'Não informadas.'}</p></section>
 <section><h2>Confirmar aceite</h2><p>Ao confirmar, você registra sua concordância comercial com esta revisão. Esta confirmação não substitui a assinatura do contrato.</p><form onSubmit={submit}><label>Seu nome completo<input name="name" required maxLength={120} autoComplete="name" disabled={busy}/></label><label className="check"><input name="consent" value="yes" type="checkbox" required disabled={busy}/><span>Li a proposta, concordo com o escopo e o investimento apresentados e autorizo o registro deste aceite pela MozArt.</span></label><button disabled={busy}>{busy?'Confirmando…':'Aceitar proposta'}</button></form></section></>}
 <footer>MozArt · One World Software</footer></main>
}
createRoot(document.getElementById('root')!).render(<App/>);