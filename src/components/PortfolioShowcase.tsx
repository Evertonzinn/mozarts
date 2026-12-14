import { useEffect, useState, type PointerEvent } from 'react';
import { projects } from '../data/portfolioProjects';
import '../styles/portfolio-showcase.css';

type Project = typeof projects[number];
const number = (n:number) => String(n).padStart(2,'0');

function Arrow({left=false}:{left?:boolean}) {
 return <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round">{left?<path d="M20 12H4m6-6-6 6 6 6"/>:<path d="M4 12h16m-6-6 6 6-6 6"/>}</svg>;
}
function ProjectArt({project}:{project:Project}) {
 const [failed,setFailed]=useState(false);
 return <div className="pf-art">
  <div className="pf-fallback" aria-hidden="true"><span>{project.mark}</span><strong>{project.title}</strong></div>
  {!failed&&<img src={project.media} alt="" width={1200} height={760} loading="lazy" decoding="async" onError={()=>setFailed(true)}/>}
  <div className="pf-glint" aria-hidden="true"/>
  <span className="pf-art-label">{project.id==='outland'?'Em desenvolvimento':'Estudo visual'}</span>
 </div>;
}
function tilt(event:PointerEvent<HTMLDivElement>){
 if(event.pointerType!=='mouse'||!window.matchMedia('(hover: hover) and (pointer: fine) and (prefers-reduced-motion: no-preference)').matches)return;
 const box=event.currentTarget;
 const r=box.getBoundingClientRect();
 if(!r.width||!r.height)return;
 const clamp=(v:number)=>Math.max(-1,Math.min(1,v));
 const x=clamp((event.clientX-r.left)/r.width*2-1);
 const y=clamp((event.clientY-r.top)/r.height*2-1);
 box.style.setProperty('--pf-rx',(-y*4).toFixed(2)+'deg');
 box.style.setProperty('--pf-ry',(x*5).toFixed(2)+'deg');
 box.style.setProperty('--pf-x',((x+1)*50).toFixed(1)+'%');
 box.style.setProperty('--pf-y',((y+1)*50).toFixed(1)+'%');
}
function resetTilt(event:PointerEvent<HTMLDivElement>){
 for(const prop of ['--pf-rx','--pf-ry','--pf-x','--pf-y'])event.currentTarget.style.removeProperty(prop);
}
export function PortfolioShowcase(){
 const [index,setIndex]=useState(0);
 const [playing,setPlaying]=useState(false);
 const [reduced,setReduced]=useState(()=>window.matchMedia('(prefers-reduced-motion: reduce)').matches);
 const project=projects[index];
 const total=projects.length;
 useEffect(()=>{
  const media=window.matchMedia('(prefers-reduced-motion: reduce)');
  const change=()=>{setReduced(media.matches);if(media.matches)setPlaying(false)};
  const hidden=()=>{if(document.hidden)setPlaying(false)};
  media.addEventListener('change',change);
  document.addEventListener('visibilitychange',hidden);
  return()=>{media.removeEventListener('change',change);document.removeEventListener('visibilitychange',hidden)};
 },[]);
 useEffect(()=>{
  if(!playing||reduced)return;
  const timer=window.setTimeout(()=>setIndex(i=>(i+1)%total),7000);
  return()=>window.clearTimeout(timer);
 },[index,playing,reduced,total]);
 const select=(i:number)=>{setPlaying(false);setIndex((i+total)%total)};
 return <section id="portfolio" className="pf-section" aria-labelledby="pf-heading">
  <div className="wrap pf-layout">
   <div className="pf-intro reveal">
    <p className="eyebrow">Portfólio / 01—{number(total)}</p>
    <h2 id="pf-heading">Projetos que <em>contam histórias.</em></h2>
    <p>Design com personalidade. Estratégia que ganha forma em cada detalhe.</p>
    <div className="pf-controls" aria-label="Navegação do portfólio">
     <button type="button" aria-label="Projeto anterior" onClick={()=>select(index-1)}><Arrow left/></button>
     <button type="button" aria-label="Próximo projeto" onClick={()=>select(index+1)}><Arrow/></button>
     <span className="pf-count" aria-hidden="true">{number(index+1)} <span>/ {number(total)}</span></span>
    </div>
    {!reduced&&<button className="pf-play" type="button" aria-pressed={playing} onClick={()=>setPlaying(p=>!p)}><span aria-hidden="true">{playing?'Ⅱ':'▷'}</span> {playing?'Pausar apresentação':'Reproduzir apresentação'}</button>}
    <p className="pf-note">Estudos visuais e projetos em desenvolvimento. Não representam cases comerciais comprovados.</p>
   </div>
   <div className="pf-gallery">
    <div className={'pf-stage pf-'+project.tone} onPointerMove={tilt} onPointerLeave={resetTilt} onPointerCancel={resetTilt} onPointerEnter={()=>setPlaying(false)}>
     <div className="pf-stage-shell">
      <article key={project.id} className="pf-feature" aria-labelledby={'pf-title-'+project.id}>
       <ProjectArt project={project}/>
       <div className="pf-info">
        <div className="pf-meta"><span>{project.category}</span><span>{number(index+1)} / {number(total)}</span></div>
        <h3 id={'pf-title-'+project.id}>{project.title}</h3>
        <p className="pf-sub">{project.subtitle}</p><p>{project.description}</p>
       </div>
      </article>
     </div>
    </div>
    <p className="pf-sr" aria-live={playing?'off':'polite'} aria-atomic="true">{'Projeto '+number(index+1)+' de '+number(total)+': '+project.title}</p>
    <div className="pf-selectors" role="group" aria-label="Selecionar projeto" onKeyDown={e=>{
      const keys=['ArrowLeft','ArrowRight','Home','End'];
      if(!keys.includes(e.key))return;
      const buttons=Array.from(e.currentTarget.querySelectorAll<HTMLButtonElement>('button'));
      const focused=buttons.indexOf(document.activeElement as HTMLButtonElement);
      const from=focused>=0?focused:index;
      const next=e.key==='Home'?0:e.key==='End'?total-1:e.key==='ArrowLeft'?(from+total-1)%total:(from+1)%total;
      e.preventDefault();select(next);buttons[next]?.focus();
     }}>
     {projects.map((item,i)=><button key={item.id} type="button" className={'pf-selector pf-'+item.tone+(i===index?' is-active':'')} aria-pressed={i===index} onClick={()=>select(i)}>
      <span className="pf-selector-number">{number(i+1)}</span>
      <span className="pf-selector-name">{item.title}</span>
      <span className="pf-selector-line" aria-hidden="true"/>
     </button>)}
    </div>
    <div className="pf-caption"><span>DESIGN · PUBLICIDADE · ESTRATÉGIA</span><span>Explore os projetos <Arrow/></span></div>
   </div>
  </div>
 </section>;
}
