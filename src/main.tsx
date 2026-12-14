import React, { useEffect, useRef, useState } from 'react';
import { createRoot } from 'react-dom/client';
import './styles.css';
import './premium.css';
import './styles/service-experience.css';
import { PortfolioShowcase } from './components/PortfolioShowcase';
import { BrandIntro } from './components/BrandIntro';
import { AnalyticsConsent } from './components/AnalyticsConsent';
import { ContactExperience } from './components/ContactExperience';
import { useScrollStory } from './components/useScrollStory';
import './styles/scroll-story.css';
import './styles/mobile-excellence.css';
import { usePremiumMedia, PremiumImage } from './brand/media';

const services = [
 {icon:'design', title:'Design & Identidade', text:'Marcas, posicionamento e experiências visuais memoráveis.', value:'Design e identidade'},
 {icon:'megaphone', title:'Publicidade & Performance', text:'Campanhas criativas que geram alcance e conversão.', value:'Publicidade e performance'},
 {icon:'layers', title:'Sites & Plataformas', text:'Soluções digitais modernas, rápidas e eficientes.', value:'Sites e plataformas'},
 {icon:'chart', title:'Estratégia & Crescimento', text:'Planejamento, conteúdo e ações para impulsionar seu negócio.', value:'Estratégia e crescimento'}
];
const process = [
 {icon:'bulb',title:'Descoberta',text:'Entendemos sua necessidade e objetivos.'},
 {icon:'pen',title:'Estratégia',text:'Planejamos a melhor solução para sua marca.'},
 {icon:'layers',title:'Criação',text:'Transformamos a estratégia em experiências reais.'},
 {icon:'rocket',title:'Resultado',text:'Buscamos valor, visibilidade e crescimento.'}
];
const nav = [['Início','#inicio'],['Serviços','#servicos'],['Portfólio','#portfolio'],['Sobre','#sobre'],['Contato','#contato']];
const paths:Record<string,React.ReactNode> = {
 design:<><rect x="3" y="3" width="18" height="13" rx="1"/><path d="M1 20h22l-2-4H3z"/></>,
 megaphone:<><path d="M3 9h6l10-5v16l-10-5H3zM7 15l2 6h4l-2-5M21 8l2-2M21 16l2 2"/></>,
 layers:<><path d="m12 2 10 5-10 5L2 7zM2 12l10 5 10-5M2 17l10 5 10-5"/></>,
 chart:<><path d="M3 21V12h4v9M10 21V8h4v13M17 21V4h4v17M2 7l6-5 5 3 8-4"/></>,
 bulb:<><path d="M8 17h8M9 21h6M8 16c0-3-4-4-4-9a8 8 0 0 1 16 0c0 5-4 6-4 9"/></>,
 pen:<><path d="m3 21 4-1L21 6l-4-4L3 16zM14 5l5 5M3 16l4 4"/></>,
 rocket:<><path d="M7 17 3 21l1-5 3-3M12 19l-1 3 6-4 4-10 1-6-6 1-10 4-4 6 3-1M7 17l-2-2 11-11"/><circle cx="16" cy="8" r="2"/></>,
 gem:<><path d="m3 3-2 6 11 13L23 9l-2-6zM1 9h22M8 3l4 19 4-19"/></>,
 target:<><circle cx="12" cy="12" r="10"/><circle cx="12" cy="12" r="5"/><path d="m12 12 10-10M18 2h4v4"/></>,
 check:<><circle cx="12" cy="12" r="10"/><path d="m7 12 3 3 7-7"/></>,
 arrow:<path d="M3 12h17m-6-6 6 6-6 6"/>,
 left:<path d="M21 12H4m6-6-6 6 6 6"/>,
 menu:<path d="M3 6h18M3 12h18M3 18h18"/>,
 close:<path d="m5 5 14 14M19 5 5 19"/>,
 play:<path d="m8 4 12 8-12 8z"/>
};
function Icon({name}:{name:string}){return <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round">{paths[name]}</svg>}
function Brand({premium=false}:{premium?:boolean}){return <a className="brand" href="#inicio" aria-label="MozArt — início">{premium?<PremiumImage name="wordmark.webp" className="official-wordmark" alt="MozArt" width={193} height={57} fallback={<><img src="/brand/emblem.svg" alt="" width="48" height="48"/><span>MozArt</span></>}/>:<><img src="/brand/emblem.svg" alt="" width="48" height="48"/><span>MozArt</span></>}</a>}
function App(){
 const premium=usePremiumMedia();
 const {active,progressRef}=useScrollStory();
 const [open,setOpen]=useState(false);
 const menuButton=useRef<HTMLButtonElement>(null);
 const navRef=useRef<HTMLElement>(null);
 const [service,setService]=useState(services[0].value);
 useEffect(()=>{
  if(!open)return;
  const desktop=window.matchMedia('(min-width: 901px)');
  const close=()=>setOpen(false);
  const key=(e:KeyboardEvent)=>{
   if(e.key==='Escape'){close();menuButton.current?.focus()}
  };
  const outside=(e:PointerEvent)=>{
   const target=e.target;
   if(target instanceof Node&&!navRef.current?.contains(target)&&!menuButton.current?.contains(target))close();
  };
  const focusOutside=(e:FocusEvent)=>{
   const target=e.target;
   if(target instanceof Node&&!navRef.current?.contains(target)&&!menuButton.current?.contains(target))close();
  };
  const resize=()=>{if(desktop.matches)close()};
  resize();
  window.addEventListener('keydown',key);
  window.addEventListener('pointerdown',outside,{passive:true});
  document.addEventListener('focusin',focusOutside);
  window.addEventListener('hashchange',close);
  desktop.addEventListener('change',resize);
  return()=>{
   window.removeEventListener('keydown',key);
   window.removeEventListener('pointerdown',outside);
   document.removeEventListener('focusin',focusOutside);
   window.removeEventListener('hashchange',close);
   desktop.removeEventListener('change',resize);
  };
 },[open]);
 useEffect(()=>{
  const hero=document.querySelector<HTMLElement>('.hero');
  const header=document.querySelector<HTMLElement>('.header');
  if(!hero||!header)return;
  const fine=window.matchMedia('(hover: hover) and (pointer: fine) and (prefers-reduced-motion: no-preference)');
  const buttons=Array.from(document.querySelectorAll<HTMLElement>('.hero .actions .btn, .header-cta'));
  let frame=0;
  let x=0,y=0;
  const render=()=>{frame=0;hero.style.setProperty('--parallax-x',x+'px');hero.style.setProperty('--parallax-y',y+'px')};
  const schedule=()=>{if(!frame)frame=window.requestAnimationFrame(render)};
  const resetHero=()=>{x=0;y=0;schedule()};
  const move=(event:PointerEvent)=>{
   if(!fine.matches||event.pointerType!=='mouse')return;
   const rect=hero.getBoundingClientRect();
   if(!rect.width||!rect.height)return;
   x=Math.max(-1,Math.min(1,(event.clientX-rect.left)/rect.width*2-1))*15;
   y=Math.max(-1,Math.min(1,(event.clientY-rect.top)/rect.height*2-1))*10;
   schedule();
  };
  const resetButton=(button:HTMLElement)=>{button.style.removeProperty('--magnet-x');button.style.removeProperty('--magnet-y')};
  const magnet=(event:PointerEvent)=>{
   const button=event.currentTarget as HTMLElement;
   if(!fine.matches||event.pointerType!=='mouse'){resetButton(button);return}
   const rect=button.getBoundingClientRect();
   const clamp=(v:number)=>Math.max(-5,Math.min(5,v));
   button.style.setProperty('--magnet-x',clamp((event.clientX-rect.left-rect.width/2)*.12)+'px');
   button.style.setProperty('--magnet-y',clamp((event.clientY-rect.top-rect.height/2)*.18)+'px');
  };
  const leave=(event:Event)=>resetButton(event.currentTarget as HTMLElement);
  const scroll=()=>header.classList.toggle('is-scrolled',window.scrollY>32);
  const reset=()=>{resetHero();buttons.forEach(resetButton)};
  scroll();
  window.addEventListener('scroll',scroll,{passive:true});
  window.addEventListener('blur',reset);
  fine.addEventListener('change',reset);
  hero.addEventListener('pointermove',move,{passive:true});
  hero.addEventListener('pointerleave',resetHero);
  hero.addEventListener('pointercancel',resetHero);
  buttons.forEach(button=>{
   button.addEventListener('pointermove',magnet,{passive:true});
   button.addEventListener('pointerleave',leave);
   button.addEventListener('pointercancel',leave);
   button.addEventListener('blur',leave);
  });
  return ()=>{
   if(frame)window.cancelAnimationFrame(frame);
   hero.style.removeProperty('--parallax-x');hero.style.removeProperty('--parallax-y');
   header.classList.remove('is-scrolled');
   window.removeEventListener('scroll',scroll);window.removeEventListener('blur',reset);
   fine.removeEventListener('change',reset);
   hero.removeEventListener('pointermove',move);hero.removeEventListener('pointerleave',resetHero);hero.removeEventListener('pointercancel',resetHero);
   buttons.forEach(button=>{resetButton(button);button.removeEventListener('pointermove',magnet);button.removeEventListener('pointerleave',leave);button.removeEventListener('pointercancel',leave);button.removeEventListener('blur',leave)});
  };
 },[]);
 return <>
 <a className="skip" href="#conteudo">Pular para conteúdo</a>
 <BrandIntro/>
 <header className={'header wrap'+(open?' menu-is-open':'')}>
  <span className="story-progress" ref={progressRef} aria-hidden="true"/>
  <Brand premium={premium}/>
  <button ref={menuButton} type="button" className="menu-toggle" aria-label={open?'Fechar menu':'Abrir menu'} aria-expanded={open} aria-controls="nav" onClick={()=>setOpen(value=>!value)}><span>{open?'Fechar':'Menu'}</span><Icon name={open?'close':'menu'}/></button>
  <nav ref={navRef} id="nav" aria-label="Navegação principal" className={open?'open':''}>
   <span className="mobile-nav-kicker" aria-hidden="true">EXPLORE A MOZART</span>
   {nav.map(([name,url],i)=><a key={url} href={url} aria-current={active===url?'location':undefined} onClick={()=>setOpen(false)}><span className="mobile-nav-index" aria-hidden="true">0{i+1}</span><span>{name}</span><span className="mobile-nav-arrow" aria-hidden="true"><Icon name="arrow"/></span></a>)}
  </nav>
  <a className="btn gold header-cta" href="#contato">Solicitar Orçamento <Icon name="arrow"/></a>
 </header>
 <main id="conteudo">
 <section id="inicio" className="hero"><div className="wrap hero-grid"><div className="hero-copy"><p className="eyebrow">Agência digital</p><h1>A arte de transformar <em>ideias em marcas.</em></h1><p className="intro">Design, publicidade e estratégia para negócios que desejam crescer, se destacar e gerar resultados reais.</p><div className="actions"><a className="btn gold" href="#servicos">Conheça nossos serviços <Icon name="arrow"/></a><a className="btn outline" href="#sobre"><Icon name="play"/> Conheça a agência</a></div><div className="benefits">{[['gem','Criatividade','com propósito'],['target','Estratégia','orientada a resultados'],['chart','Marcas que','se destacam']].map(([i,a,b])=><div key={i}><Icon name={i}/><span>{a}<br/>{b}</span></div>)}</div></div><div className="hero-art living-hero" aria-hidden="true">
   <div className="silk s1"/><div className="silk s2"/><div className="silk s3"/>
   <div className="living-entrance">
    <div className="living-aura"/>
    <div className="living-float">
     <div className="living-disc">
      {premium?<PremiumImage name="emblem.webp" className="living-mark" alt="" width={800} height={800} fallback={<img className="living-mark" src="/brand/emblem.svg" alt="" width="500" height="500"/>}/>:<img className="living-mark" src="/brand/emblem.svg" alt="" width="500" height="500"/>}
      <span className="living-reflection"/>
     </div>
     <span className="living-spark spark-one"/><span className="living-spark spark-two"/><span className="living-spark spark-three"/>
    </div>
   </div>
   <div className="shine"/>
  </div></div></section>
 <section id="servicos" className="section services sv-section" aria-labelledby="sv-heading">
  <div className="wrap">
   <div className="sv-heading reveal">
    <div><p className="eyebrow">Nossas soluções / 01—04</p><h2 id="sv-heading">Soluções completas <em>para sua marca.</em></h2></div>
    <p>Estratégia, design e tecnologia integrados para conquistar visibilidade, autoridade e resultados.</p>
   </div>
   <div className="sv-grid reveal">
    {services.map((s,i)=><a className={'sv-card sv-'+s.icon} key={s.title} href="#contato" onClick={()=>setService(s.value)}
      onPointerMove={event=>{
       if(event.pointerType!=='mouse'||!window.matchMedia('(hover: hover) and (pointer: fine) and (prefers-reduced-motion: no-preference)').matches)return;
       const el=event.currentTarget,rect=el.getBoundingClientRect();
       if(!rect.width||!rect.height)return;
       const clamp=(v:number)=>Math.min(1,Math.max(0,v));
       const x=clamp((event.clientX-rect.left)/rect.width),y=clamp((event.clientY-rect.top)/rect.height);
       el.style.setProperty('--sv-x',(x*100).toFixed(1)+'%');el.style.setProperty('--sv-y',(y*100).toFixed(1)+'%');
       el.style.setProperty('--sv-rx',((.5-y)*5).toFixed(2)+'deg');el.style.setProperty('--sv-ry',((x-.5)*5).toFixed(2)+'deg');
      }}
      onPointerLeave={event=>{for(const key of ['--sv-x','--sv-y','--sv-rx','--sv-ry'])event.currentTarget.style.removeProperty(key)}}
      onPointerCancel={event=>{for(const key of ['--sv-x','--sv-y','--sv-rx','--sv-ry'])event.currentTarget.style.removeProperty(key)}}>
     <div className="sv-surface">
      <div className="sv-visual" aria-hidden="true"><div className="sv-orbit"/><div className="sv-orbit sv-orbit-inner"/><span className="sv-icon"><Icon name={s.icon}/></span><span className="sv-star">✦</span><span className="sv-index">0{i+1}</span></div>
      <div className="sv-content"><h3>{s.title}</h3><p>{s.text}</p></div>
      <div className="sv-action"><span>Solicitar orçamento</span><span className="sv-arrow"><Icon name="arrow"/></span></div>
     </div>
    </a>)}
   </div>
   <div className="sv-footer"><span>DESIGN · PUBLICIDADE · ESTRATÉGIA</span><a href="#contato">Vamos conversar sobre seu projeto <Icon name="arrow"/></a></div>
  </div>
 </section>
 <PortfolioShowcase/>
 <section className="section story-process" id="processo" aria-labelledby="story-process-title">
  <div className="wrap">
   <div className="story-heading reveal"><div><p className="eyebrow">Nosso processo / 01—04</p><h2 id="story-process-title">Da ideia <em>ao resultado.</em></h2></div><p>Um processo que conecta descoberta, estratégia e criação aos objetivos da sua marca.</p></div>
   <ol className="story-timeline reveal">{process.map((s,i)=><li key={s.title} className="story-step" style={{'--story-step':i} as React.CSSProperties}>
    <div className="story-step-top"><span className="story-step-icon"><Icon name={s.icon}/></span><span className="story-step-number">0{i+1}</span></div>
    <h3>{s.title}</h3><p>{s.text}</p>
   </li>)}</ol>
  </div>
 </section>
 <section id="sobre" className="about story-about" aria-labelledby="story-about-title">
  <div className="wrap story-about-grid">
   <figure className="story-studio reveal">
    <div className="studio" aria-hidden="true"><div className="desk"/><div className="laptop"><div className="screen"><img src="/brand/emblem.svg" alt=""/></div><div className="keyboard"/></div><div className="mug">M</div>{premium&&<PremiumImage name="studio.webp" className="studio-premium" alt="" width={497} height={182} loading="lazy"/>}</div>
    <figcaption><span>MOZART / UNIVERSO CRIATIVO</span><span>Design · Estratégia</span></figcaption>
   </figure>
   <div className="story-about-copy reveal">
    <p className="eyebrow">Sobre a MozArt</p><h2 id="story-about-title">Mais que uma agência, <em>uma parceira estratégica.</em></h2>
    <p>Unimos criatividade, tecnologia e estratégia para construir marcas fortes, criar experiências digitais marcantes e buscar resultados consistentes para nossos clientes.</p>
    <ul className="story-values">{['Atendimento próximo e consultivo','Soluções personalizadas','Foco em resultados reais'].map(s=><li key={s}><Icon name="check"/>{s}</li>)}</ul>
    <a className="btn outline story-about-cta" href="#contato">Vamos conversar <Icon name="arrow"/></a>
   </div>
  </div>
 </section>
 <ContactExperience services={services} service={service} onServiceChange={setService}/>
 </main>
 <footer className="footer wrap"><div className="footer-top"><Brand premium={premium}/><nav aria-label="Rodapé">{nav.map(([n,u])=><a key={u} href={u}>{n}</a>)}</nav><a className="footer-contact" href="#contato">Contato <Icon name="arrow"/></a></div><div className="footer-bottom"><span>© {new Date().getFullYear()} MozArt. Todos os direitos reservados.</span><span>Design • Publicidade • Estratégia</span><span>Desenvolvido por One World Software</span></div><AnalyticsConsent/></footer>
 </>;
}
createRoot(document.getElementById('root')!).render(<App/>);
