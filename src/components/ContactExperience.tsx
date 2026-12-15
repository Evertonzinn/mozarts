import { useState, useEffect, useRef, type FormEvent } from 'react';
import '../styles/contact-experience.css';
import { api, message as apiMessage } from '../access/api';

type Service={title:string;value:string};
type Props={services:readonly Service[];service:string;onServiceChange:(value:string)=>void;open:boolean;onOpenChange:(value:boolean)=>void};

function Arrow(){return <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round"><path d="M3 12h17m-6-6 6 6-6 6"/></svg>}

export function ContactExperience({services,service,onServiceChange,open,onOpenChange}:Props){
 const [message,setMessage]=useState('');
 const [status,setStatus]=useState('');
 const [submissionEnabled,setSubmissionEnabled]=useState(false);
 const [busy,setBusy]=useState(false);
 const requestId=useRef<string|null>(null);
 useEffect(()=>{
  if(!open)return;let live=true;setSubmissionEnabled(false);
  api<{enabled:boolean}>('/public/briefing/status').then(v=>{if(live)setSubmissionEnabled(v.enabled===true)}).catch(()=>{if(live)setSubmissionEnabled(false)});
  return()=>{live=false};
 },[open]);
 async function submit(event:FormEvent<HTMLFormElement>){
  event.preventDefault();if(busy)return;
  const form=event.currentTarget;
  if(!submissionEnabled){setStatus('Envio indisponível. Nenhuma solicitação foi enviada.');return}
  const data=new FormData(form);
  if(!String(data.get('nome')??'').trim()||!String(data.get('mensagem')??'').trim()){setStatus('Preencha nome e briefing.');return}
  setBusy(true);setStatus('');
  try{
   if(!requestId.current)requestId.current=crypto.randomUUID();
   const result=await api<{accepted:boolean}>('/public/briefing',{requestId:requestId.current,displayName:data.get('nome'),email:data.get('email'),company:data.get('empresa')??'',service:data.get('servico'),briefing:data.get('mensagem'),consent:data.get('consentimento')==='sim',honeypot:data.get('bot-field')??''});
   if(result.accepted!==true)throw new Error('Confirmação ausente');
   requestId.current=null;form.reset();setMessage('');setStatus('Solicitação recebida. Nossa equipe analisará seu briefing.');
  }catch(error){setStatus(apiMessage(error))}
  finally{setBusy(false)}
 }
 return <section id="contato" className="section cx-section" aria-labelledby="ref-contact-title">
  <div className="wrap ref-contact-banner"><h2 id="ref-contact-title">Vamos construir<br/>algo extraordinário juntos?</h2><p>Fale com a nossa equipe e descubra como a MozArt pode impulsionar o seu negócio.</p><button type="button" className="btn gold" aria-expanded={open} aria-controls="ref-briefing" onClick={()=>onOpenChange(!open)}>{open?'Recolher briefing':'Solicitar orçamento'} <Arrow/></button></div>
  <div id="ref-briefing" className="wrap cx-layout" hidden={!open}>
   <div className="cx-intro reveal">
    <p className="eyebrow">Vamos conversar / 01</p>
    <h2 id="cx-heading">Grandes ideias <em>começam com uma conversa.</em></h2>
    <p>Conte sobre seu negócio e seus objetivos. Vamos entender como design, publicidade e estratégia podem contribuir para o seu próximo projeto.</p>
    <div className="cx-steps" aria-label="Etapas do contato">
     <div><span>01</span><p><strong>Seu briefing</strong>Compartilhe o contexto e o que você precisa.</p></div>
     <div><span>02</span><p><strong>Entendimento</strong>Alinhamos necessidades e objetivos do projeto.</p></div>
     <div><span>03</span><p><strong>Próximos passos</strong>Definimos uma proposta alinhada ao escopo.</p></div>
    </div>
    <div className="cx-signature" aria-hidden="true"><img src="/brand/emblem.svg" alt="" width="45" height="45"/><span>MozArt<small>Design · Publicidade · Estratégia</small></span></div>
   </div>
   <form id="formulario" className="cx-form" name="orcamento" method="POST" onSubmit={submit} onChange={()=>{requestId.current=null;setStatus('')}}>
    <p hidden><label>Não preencha<input name="bot-field" tabIndex={-1} autoComplete="off"/></label></p>
    <div className="cx-form-heading"><p className="eyebrow">Briefing do projeto</p><h3>Conte sua ideia.</h3><p>Campos com * são obrigatórios.</p></div>
    {!submissionEnabled&&<p id="cx-availability" className="cx-availability"><span aria-hidden="true"/>Envio temporariamente indisponível. Nenhum dado será enviado enquanto o serviço estiver indisponível.</p>}
    <fieldset className="cx-services" disabled={busy}>
     <legend>Qual solução você procura? *</legend>
     <div className="cx-service-grid">
      {services.map((item,i)=><label className="cx-service" key={item.value}>
       <input type="radio" name="servico" value={item.value} checked={service===item.value} onChange={()=>onServiceChange(item.value)} required/>
       <span className="cx-service-option"><span className="cx-service-number">0{i+1}</span><span>{item.title}</span><span className="cx-radio" aria-hidden="true"/></span>
      </label>)}
     </div>
    </fieldset>
    <div className="cx-fields">
     <label className="cx-field"><span>Nome completo *</span><input name="nome" disabled={busy} autoComplete="name" placeholder="Seu nome" required maxLength={120} onInput={e=>e.currentTarget.setCustomValidity('')}/></label>
     <label className="cx-field"><span>E-mail *</span><input name="email" disabled={busy} type="email" autoComplete="email" placeholder="voce@empresa.com.br" required maxLength={254}/></label>
     <label className="cx-field cx-full"><span>Empresa <small>Opcional</small></span><input name="empresa" disabled={busy} autoComplete="organization" placeholder="Nome da sua empresa ou marca" maxLength={120}/></label>
     <label className="cx-field cx-full"><span>Sobre seu projeto *</span><textarea name="mensagem" disabled={busy} placeholder="Quais são os seus objetivos? Conte um pouco sobre o projeto..." required maxLength={3000} rows={5} value={message} onChange={e=>{e.currentTarget.setCustomValidity('');setMessage(e.target.value)}}/><small className="cx-count">{message.length} / 3000 caracteres</small></label>
    </div>
    <label className="cx-consent"><input type="checkbox" name="consentimento" disabled={busy} value="sim" required/><span>Autorizo o uso dos dados informados para responder a esta solicitação comercial. Não inclua informações sensíveis.</span></label>
    <button className="btn gold cx-submit" type="submit" disabled={!submissionEnabled||busy} aria-describedby={!submissionEnabled?'cx-availability':undefined}>{busy?'Enviando…':submissionEnabled?'Enviar solicitação':'Envio indisponível'} <Arrow/></button>
    <p className="cx-status" role="status">{status}</p>
   </form>
  </div>
 </section>;
}
