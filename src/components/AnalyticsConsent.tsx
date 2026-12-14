import { useEffect, useState } from 'react';
import '../styles/analytics-consent.css';

const ID='G-8KFGNFZF83';
const KEY='mozart:analytics-consent:v1';
type Choice='granted'|'denied';
type AnalyticsWindow=Window & {dataLayer?:unknown[];gtag?:(...args:unknown[])=>void;[key:`ga-disable-${string}`]:boolean|undefined};
const analyticsWindow=window as AnalyticsWindow;
const enabled=import.meta.env.PROD&&location.protocol==='https:'&&['mozarts.com.br','www.mozarts.com.br'].includes(location.hostname);
const denied={analytics_storage:'denied',ad_storage:'denied',ad_user_data:'denied',ad_personalization:'denied'} as const;
function readChoice():Choice|null{
 try{const value=localStorage.getItem(KEY);return value==='granted'||value==='denied'?value:null}catch{return null}
}
function startAnalytics(){
 if(!enabled)return;
 analyticsWindow[`ga-disable-${ID}`]=false;
 if(document.getElementById('mozart-ga4')){
  analyticsWindow.gtag?.('consent','update',{...denied,analytics_storage:'granted'});
  return;
 }
 analyticsWindow.dataLayer=analyticsWindow.dataLayer||[];
 analyticsWindow.gtag=function(){analyticsWindow.dataLayer?.push(arguments)};
 const gtag=analyticsWindow.gtag;
 gtag('consent','default',denied);
 gtag('consent','update',{...denied,analytics_storage:'granted'});
 gtag('js',new Date());
 let referrer='';
 try{if(document.referrer)referrer=new URL(document.referrer).origin}catch{/* Ignore malformed referrers. */}
 gtag('config',ID,{allow_google_signals:false,allow_ad_personalization_signals:false,page_location:location.origin+location.pathname,page_referrer:referrer});
 const script=document.createElement('script');
 script.id='mozart-ga4';script.async=true;
 script.src='https://www.googletagmanager.com/gtag/js?id='+encodeURIComponent(ID);
 script.referrerPolicy='strict-origin';
 script.onerror=()=>script.remove();
 document.head.appendChild(script);
}
function stopAnalytics(){
 analyticsWindow[`ga-disable-${ID}`]=true;
 const loaded=Boolean(document.getElementById('mozart-ga4'));
 if(loaded)analyticsWindow.gtag?.('consent','update',denied);
 // Clear only GA cookies for this site, never unrelated applications.
 for(const entry of document.cookie.split(';')){
  const name=entry.trim().split('=')[0];
  if(name!=='_ga'&&!name.startsWith('_ga_'))continue;
  const expired=name+'=; Max-Age=0; Path=/; SameSite=Lax';
  document.cookie=expired;
  if(enabled)document.cookie=expired+'; Domain=mozarts.com.br; Secure';
 }
}
export function AnalyticsConsent(){
 const [choice,setChoice]=useState<Choice|null>(readChoice);
 const [open,setOpen]=useState(()=>readChoice()===null);
 const [notice,setNotice]=useState('');
 useEffect(()=>{
  if(choice==='granted')startAnalytics();else if(enabled)stopAnalytics();
 },[choice]);
 useEffect(()=>{
  const sync=(event:StorageEvent)=>{
   if(event.key!==KEY&&event.key!==null)return;
   const next=readChoice();
   if(next!=='granted')stopAnalytics();
   setChoice(next);setOpen(next===null);
  };
  window.addEventListener('storage',sync);
  return()=>window.removeEventListener('storage',sync);
 },[]);
 function choose(value:Choice){
  if(value==='denied')stopAnalytics();
  try{localStorage.setItem(KEY,value);setNotice('')}catch{setNotice('Preferência aplicada nesta página; não foi possível salvá-la no navegador.')}
  setChoice(value);setOpen(false);
 }
 return <>
  <div className="analytics-footer"><button type="button" className="analytics-settings" aria-expanded={open} aria-controls={open?'analytics-preferences':undefined} onClick={()=>setOpen(v=>!v)}>Preferências de cookies</button>{notice&&<span role="status">{notice}</span>}</div>
  {open&&<aside id="analytics-preferences" className="analytics-panel" aria-label="Preferências de privacidade">
   <p className="eyebrow">PRIVACIDADE · MOZART</p>
   <h2>Você escolhe.</h2>
   <p>Com sua autorização, usamos o Google Analytics para medir visitas e entender a navegação. Essa medição é opcional e não é necessária para usar o site. Você pode mudar sua escolha no rodapé.</p>
   <a href="https://policies.google.com/privacy?hl=pt-BR" target="_blank" rel="noopener noreferrer">Privacidade do Google</a>
   <div className="analytics-actions"><button type="button" onClick={()=>choose('denied')}>Recusar medição</button><button type="button" onClick={()=>choose('granted')}>Aceitar medição</button></div>
  </aside>}
 </>;
}
