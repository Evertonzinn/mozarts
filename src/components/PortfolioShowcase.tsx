import { useEffect, useRef, useState } from 'react';
import { projects } from '../data/portfolioProjects';
import '../styles/portfolio-showcase.css';

type Project=typeof projects[number];
function Arrow({left=false}:{left?:boolean}){return <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round">{left?<path d="M20 12H4m6-6-6 6 6 6"/>:<path d="M4 12h16m-6-6 6 6-6 6"/>}</svg>}
function Art({project}:{project:Project}){
 const [failed,setFailed]=useState(false);
 return <div className="ref-pf-art">
  <div className="pf-fallback" aria-hidden="true"><span>{project.mark}</span><strong>{project.title}</strong></div>
  {!failed&&<img src={project.media} alt="" loading="lazy" decoding="async" onError={()=>setFailed(true)}/>}
  <span className="ref-pf-overlay">{project.subtitle} · {project.id==='outland'?'Em desenvolvimento':'Estudo visual'}</span>
 </div>;
}
export function PortfolioShowcase(){
 const rail=useRef<HTMLDivElement>(null);
 const [position,setPosition]=useState({prev:false,next:true});
 useEffect(()=>{
  const el=rail.current;if(!el)return;
  const update=()=>{const prev=el.scrollLeft>3;const next=el.scrollLeft+el.clientWidth<el.scrollWidth-3;setPosition(old=>old.prev===prev&&old.next===next?old:{prev,next})};
  update();el.addEventListener('scroll',update,{passive:true});
  const observer=typeof ResizeObserver!=='undefined'?new ResizeObserver(update):null;observer?.observe(el);
  window.addEventListener('resize',update);
  return()=>{el.removeEventListener('scroll',update);observer?.disconnect();window.removeEventListener('resize',update)};
 },[]);
 function go(direction:number){
  const el=rail.current;if(!el)return;
  const first=el.firstElementChild as HTMLElement|null;
  const second=first?.nextElementSibling as HTMLElement|null;
  const step=first&&second?second.offsetLeft-first.offsetLeft:el.clientWidth;
  el.scrollBy({left:direction*step,behavior:window.matchMedia('(prefers-reduced-motion: reduce)').matches?'auto':'smooth'});
 }
 return <section id="portfolio" className="pf-section ref-portfolio" aria-labelledby="pf-heading">
  <div className="wrap pf-layout">
   <div className="pf-intro reveal">
    <p className="eyebrow">Portfólio</p>
    <h2 id="pf-heading">Projetos que<br/>contam histórias</h2>
    <p>Conheça alguns trabalhos que traduzem a essência da nossa criatividade e estratégia.</p>
    <p className="pf-note">Estudos visuais e projetos em desenvolvimento.</p>
    <div className="pf-controls" aria-label="Navegação do portfólio"><button type="button" aria-label="Projetos anteriores" disabled={!position.prev} onClick={()=>go(-1)}><Arrow left/></button><button type="button" aria-label="Próximos projetos" disabled={!position.next} onClick={()=>go(1)}><Arrow/></button></div>
   </div>
   <div className="ref-pf-rail" ref={rail} tabIndex={0} aria-label="Portfólio de quatro projetos, navegue horizontalmente" onKeyDown={e=>{if(e.target===e.currentTarget&&(e.key==='ArrowLeft'||e.key==='ArrowRight')){e.preventDefault();go(e.key==='ArrowLeft'?-1:1)}}}>
    {projects.map(project=><article key={project.id} className={'ref-pf-card pf-'+project.tone} tabIndex={0} aria-label={project.title+' — '+project.subtitle}><Art project={project}/><h3 className="pf-sr">{project.title}</h3><p className="pf-sr">{project.description}</p></article>)}
   </div>
  </div>
 </section>;
}
