import { useEffect, useRef, useState } from 'react';
import { projects } from '../data/portfolioProjects';
import '../styles/portfolio-showcase.css';

function Arrow({left=false}:{left?:boolean}) {
 return <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round">{left?<path d="M20 12H4m6-6-6 6 6 6"/>:<path d="M4 12h16m-6-6 6 6-6 6"/>}</svg>;
}
function ProjectArt({project}:{project:typeof projects[number]}) {
 const [failed,setFailed]=useState(false);
 return <div className="pf-art">
  <div className="pf-fallback" aria-hidden="true"><span>{project.mark}</span><strong>{project.title}</strong></div>
  {!failed&&<img src={project.media} alt="" width={1200} height={760} loading="lazy" decoding="async" onError={()=>setFailed(true)}/>}
  <div className="pf-glint" aria-hidden="true"/>
  <span className="pf-art-label">{project.id==='outland'?'Em desenvolvimento':'Estudo visual'}</span>
 </div>;
}
export function PortfolioShowcase(){
 const rail=useRef<HTMLDivElement>(null);
 const [position,setPosition]=useState({index:0,prev:false,next:true});
 useEffect(()=>{
  const el=rail.current;if(!el)return;
  const update=()=>{
   const cards=Array.from(el.children) as HTMLElement[];
   const first=cards[0]?.offsetLeft??0;
   const index=cards.reduce((best,c,i)=>Math.abs(c.offsetLeft-first-el.scrollLeft)<Math.abs((cards[best]?.offsetLeft??first)-first-el.scrollLeft)?i:best,0);
   setPosition({index,prev:el.scrollLeft>3,next:el.scrollLeft+el.clientWidth<el.scrollWidth-3});
  };
  update();el.addEventListener('scroll',update,{passive:true});
  const observer=typeof ResizeObserver!=='undefined'?new ResizeObserver(update):null;observer?.observe(el);window.addEventListener('resize',update);
  return()=>{el.removeEventListener('scroll',update);observer?.disconnect();window.removeEventListener('resize',update)};
 },[]);
 function go(direction:number){
  const el=rail.current;if(!el)return;
  const cards=Array.from(el.children) as HTMLElement[];
  const target=cards[Math.max(0,Math.min(cards.length-1,position.index+direction))];
  if(target)el.scrollTo({left:target.offsetLeft-cards[0].offsetLeft,behavior:window.matchMedia('(prefers-reduced-motion: reduce)').matches?'auto':'smooth'});
 }
 return <section id="portfolio" className="pf-section" aria-labelledby="pf-heading">
  <div className="wrap pf-layout">
   <div className="pf-intro reveal">
    <p className="eyebrow">Portfólio / 01—04</p>
    <h2 id="pf-heading">Projetos que <em>contam histórias.</em></h2>
    <p>Design com personalidade. Estratégia que ganha forma em cada detalhe.</p>
    <div className="pf-controls" aria-label="Navegação do portfólio">
     <button type="button" aria-label="Projeto anterior" disabled={!position.prev} onClick={()=>go(-1)}><Arrow left/></button>
     <button type="button" aria-label="Próximo projeto" disabled={!position.next} onClick={()=>go(1)}><Arrow/></button>
     <span className="pf-count" aria-live="polite">{String(position.index+1).padStart(2,'0')} <span>/ 04</span></span>
    </div>
    <p className="pf-note">Estudos visuais e projetos em desenvolvimento. Não representam cases comerciais comprovados.</p>
   </div>
   <div className="pf-gallery">
    <div className="pf-rail" ref={rail} tabIndex={0} aria-label="Quatro projetos, navegue horizontalmente" onKeyDown={e=>{if(e.key==='ArrowLeft'||e.key==='ArrowRight'){e.preventDefault();go(e.key==='ArrowLeft'?-1:1)}}}>
     {projects.map((project,i)=><article className={'pf-card pf-'+project.tone} key={project.id}>
      <ProjectArt project={project}/>
      <div className="pf-info"><div className="pf-meta"><span>{project.category}</span><span>0{i+1}</span></div><h3>{project.title}</h3><p className="pf-sub">{project.subtitle}</p><p>{project.description}</p></div>
     </article>)}
    </div>
    <div className="pf-caption"><span>DESIGN · PUBLICIDADE · ESTRATÉGIA</span><span>Deslize para explorar <Arrow/></span></div>
   </div>
  </div>
 </section>;
}
