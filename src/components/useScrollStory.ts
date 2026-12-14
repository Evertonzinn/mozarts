import { useEffect, useRef, useState } from 'react';

const SECTIONS=['inicio','servicos','portfolio','processo','sobre','contato'] as const;
const MOTION='(prefers-reduced-motion: reduce)';

export function useScrollStory(){
 const progressRef=useRef<HTMLSpanElement>(null);
 const [active,setActive]=useState('#inicio');
 useEffect(()=>{
  const media=window.matchMedia(MOTION);
  const sections=SECTIONS.map(id=>document.getElementById(id)).filter((el):el is HTMLElement=>el!==null);
  const header=document.querySelector<HTMLElement>('.header');
  const reveals=Array.from(document.querySelectorAll<HTMLElement>('.reveal'));
  let frame=0;
  let lastActive='';
  let observer:IntersectionObserver|null=null;
  const revealAll=()=>{reveals.forEach(el=>{el.classList.remove('observe');el.classList.add('visible')})};
  const initReveal=()=>{
   observer?.disconnect();observer=null;
   if(media.matches||!('IntersectionObserver' in window)){revealAll();return}
   observer=new IntersectionObserver(entries=>{
    entries.forEach(entry=>{
     if(entry.isIntersecting){entry.target.classList.add('visible');observer?.unobserve(entry.target)}
    });
   },{threshold:0.08});
   for(const el of reveals){
    if(el.classList.contains('visible'))continue;
    el.classList.add('observe');observer.observe(el);
   }
  };
  const focus=(event:FocusEvent)=>{
   if(event.target instanceof Element){
    const el=event.target.closest('.reveal');
    if(el){el.classList.add('visible');observer?.unobserve(el)}
   }
  };
  const render=()=>{
   frame=0;
   const viewport=window.innerHeight;
   const height=document.documentElement.scrollHeight-viewport;
   const progress=height>0?Math.max(0,Math.min(1,window.scrollY/height)):0;
   if(progressRef.current)progressRef.current.style.setProperty('--story-progress',String(progress));
   const marker=(header?.getBoundingClientRect().height??0)+Math.min(100,viewport*.15);
   let current='#inicio';
   for(const section of sections){
    if(section.getBoundingClientRect().top<=marker)current='#'+(section.id==='processo'?'portfolio':section.id);
   }
   if(height>0&&window.scrollY>=height-3)current='#contato';
   if(lastActive!==current){lastActive=current;setActive(current)}
  };
  const schedule=()=>{if(!frame)frame=window.requestAnimationFrame(render)};
  const motionChange=()=>{initReveal();schedule()};
  initReveal();schedule();
  const resize=typeof ResizeObserver!=='undefined'?new ResizeObserver(schedule):null;
  resize?.observe(document.body);
  window.addEventListener('scroll',schedule,{passive:true});
  window.addEventListener('resize',schedule,{passive:true});
  window.addEventListener('hashchange',schedule);
  document.addEventListener('focusin',focus);
  media.addEventListener('change',motionChange);
  return()=>{
   if(frame)window.cancelAnimationFrame(frame);
   observer?.disconnect();resize?.disconnect();
   window.removeEventListener('scroll',schedule);window.removeEventListener('resize',schedule);
   window.removeEventListener('hashchange',schedule);document.removeEventListener('focusin',focus);
   media.removeEventListener('change',motionChange);
   reveals.forEach(el=>el.classList.remove('observe'));
  };
 },[]);
 return {active,progressRef};
}
