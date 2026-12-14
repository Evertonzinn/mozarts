import { useEffect, useState } from 'react';
import { PremiumImage } from '../brand/media';
import '../styles/brand-intro.css';

const SESSION_KEY='mozart:brand-intro:m08';
const MOTION_QUERY='(prefers-reduced-motion: reduce)';

function shouldShow(){
 if(window.matchMedia(MOTION_QUERY).matches||document.hidden)return false;
 if(window.location.hash&&window.location.hash!=='#inicio')return false;
 try{return sessionStorage.getItem(SESSION_KEY)!=='1'}catch{return false}
}

/** Decorative brand reveal, not a loading indicator or interaction gate. */
export function BrandIntro(){
 const [visible,setVisible]=useState(shouldShow);
 useEffect(()=>{
  if(!visible)return;
  try{sessionStorage.setItem(SESSION_KEY,'1')}catch{/* Storage may be unavailable. */}
  const motion=window.matchMedia(MOTION_QUERY);
  const dismiss=()=>setVisible(false);
  const onMotion=()=>{if(motion.matches)dismiss()};
  const onVisibility=()=>{if(document.hidden)dismiss()};
  const timeout=window.setTimeout(dismiss,1000);
  window.addEventListener('keydown',dismiss);
  window.addEventListener('pointerdown',dismiss,{passive:true});
  window.addEventListener('wheel',dismiss,{passive:true});
  window.addEventListener('scroll',dismiss,{passive:true});
  window.addEventListener('hashchange',dismiss);
  document.addEventListener('focusin',dismiss);
  document.addEventListener('visibilitychange',onVisibility);
  motion.addEventListener('change',onMotion);
  return()=>{
   window.clearTimeout(timeout);
   window.removeEventListener('keydown',dismiss);
   window.removeEventListener('pointerdown',dismiss);
   window.removeEventListener('wheel',dismiss);
   window.removeEventListener('scroll',dismiss);
   window.removeEventListener('hashchange',dismiss);
   document.removeEventListener('focusin',dismiss);
   document.removeEventListener('visibilitychange',onVisibility);
   motion.removeEventListener('change',onMotion);
  };
 },[visible]);
 if(!visible)return null;
 return <div className="brand-intro" aria-hidden="true" onAnimationEnd={event=>{if(event.target===event.currentTarget&&event.animationName==='mozart-intro-exit')setVisible(false)}}>
  <div className="brand-intro-halo"/>
  <div className="brand-intro-composition">
   <div className="brand-intro-frame">
    <div className="brand-intro-orbit"/>
    <div className="brand-intro-disc">
     <PremiumImage name="emblem.webp" className="brand-intro-mark" alt="" width={800} height={800} fallback={<img className="brand-intro-mark" src="/brand/emblem.svg" alt="" width="500" height="500"/>}/>
     <span className="brand-intro-reflection"/>
    </div>
   </div>
   <span className="brand-intro-name">MozArt</span>
   <span className="brand-intro-signature">Design · Publicidade · Estratégia</span>
   <span className="brand-intro-line"/>
  </div>
 </div>;
}
