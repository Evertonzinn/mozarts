import { useState, type FormEvent } from 'react';
import '../styles/contact-experience.css';

type Service={title:string;value:string};
type Props={services:readonly Service[];service:string;onServiceChange:(value:string)=>void;open:boolean;onOpenChange:(value:boolean)=>void};

// The static Netlify form remains supported only when explicitly enabled
// on a deployment with verified Forms processing. Self-hosted Caddy defaults off.
const submissionEnabled=import.meta.env.PROD&&import.meta.env.VITE_MOZART_NETLIFY_FORMS==='true';

function Arrow(){return <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round"><path d="M3 12h17m-6-6 6 6-6 6"/></svg>}

export function ContactExperience({services,service,onServiceChange,open,onOpenChange}:Props){
 const [message,setMessage]=useState('');
 const [status,setStatus]=useState('');
 function submit(event:FormEvent<HTMLFormElement>){
  const form=event.currentTarget;
  for(const name of ['nome','mensagem']){
   const field=form.elements.namedItem(name);
   if((field instanceof HTMLInputElement||field instanceof HTMLTextAreaElement)&&!field.value.trim()){
    event.preventDefault();field.setCustomValidity('Preencha este campo com um texto válido.');field.reportValidity();return;
   }
  }
  if(!submissionEnabled){
   event.preventDefault();
   setStatus('Briefing validado neste navegador. Nenhuma solicitação foi enviada.');
  }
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
   <form id="formulario" className="cx-form" name="orcamento" method="POST" action="/obrigado.html" onSubmit={submit} onChange={()=>setStatus('')}>
    <input type="hidden" name="form-name" value="orcamento"/>
    <p hidden><label>Não preencha<input name="bot-field" tabIndex={-1} autoComplete="off"/></label></p>
    <div className="cx-form-heading"><p className="eyebrow">Briefing do projeto</p><h3>Conte sua ideia.</h3><p>Campos com * são obrigatórios.</p></div>
    {!submissionEnabled&&<p id="cx-availability" className="cx-availability"><span aria-hidden="true"/>Envio temporariamente indisponível. Você pode testar o formulário, mas os dados não serão enviados.</p>}
    <fieldset className="cx-services">
     <legend>Qual solução você procura? *</legend>
     <div className="cx-service-grid">
      {services.map((item,i)=><label className="cx-service" key={item.value}>
       <input type="radio" name="servico" value={item.value} checked={service===item.value} onChange={()=>onServiceChange(item.value)} required/>
       <span className="cx-service-option"><span className="cx-service-number">0{i+1}</span><span>{item.title}</span><span className="cx-radio" aria-hidden="true"/></span>
      </label>)}
     </div>
    </fieldset>
    <div className="cx-fields">
     <label className="cx-field"><span>Nome completo *</span><input name="nome" autoComplete="name" placeholder="Seu nome" required maxLength={120} onInput={e=>e.currentTarget.setCustomValidity('')}/></label>
     <label className="cx-field"><span>E-mail *</span><input name="email" type="email" autoComplete="email" placeholder="voce@empresa.com.br" required maxLength={254}/></label>
     <label className="cx-field cx-full"><span>Empresa <small>Opcional</small></span><input name="empresa" autoComplete="organization" placeholder="Nome da sua empresa ou marca" maxLength={120}/></label>
     <label className="cx-field cx-full"><span>Sobre seu projeto *</span><textarea name="mensagem" placeholder="Quais são os seus objetivos? Conte um pouco sobre o projeto..." required maxLength={3000} rows={5} value={message} onChange={e=>{e.currentTarget.setCustomValidity('');setMessage(e.target.value)}}/><small className="cx-count">{message.length} / 3000 caracteres</small></label>
    </div>
    <label className="cx-consent"><input type="checkbox" name="consentimento" value="sim" required/><span>Autorizo o uso dos dados informados para responder a esta solicitação comercial. Não inclua informações sensíveis.</span></label>
    <button className="btn gold cx-submit" type="submit" aria-describedby={!submissionEnabled?'cx-availability':undefined}>{submissionEnabled?'Enviar solicitação':'Validar briefing'} <Arrow/></button>
    <p className="cx-status" role="status">{status}</p>
   </form>
  </div>
 </section>;
}
