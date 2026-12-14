import { useEffect, useRef } from 'react';
import '../styles/context-cursor.css';

const QUERY='(hover: hover) and (pointer: fine) and (prefers-reduced-motion: no-preference) and (forced-colors: none)';
const NATIVE='input,textarea,select,option,label,form,[contenteditable]:not([contenteditable="false"]),[role="textbox"],[data-native-cursor],button:disabled,[aria-disabled="true"]';

/** A decorative companion to the native pointer; never intercepts interaction. */
export function ContextCursor(){
 const ref=useRef<HTMLDivElement>(null);
 useEffect(()=>{
  const node=ref.current;
  if(!node)return;
  const media=window.matchMedia(QUERY);
  let frame=0;
  let x=0,y=0;
  let mode='default';
  let hasPoint=false;
  const hide=()=>{
   if(frame)window.cancelAnimationFrame(frame);
   frame=0;hasPoint=false;
   node.removeAttribute('data-visible');
   node.removeAttribute('data-pressed');
  };
  const classify=(target:Element|null)=>{
   if(!target||target.closest(NATIVE)||document.hidden)return null;
   if(window.getSelection()?.type==='Range')return null;
   if(target.closest('.pf-selector,.pf-controls button,.pf-play'))return 'project-control';
   if(target.closest('.sv-card'))return 'service';
   if(target.closest('.btn,button,[role="button"]'))return 'action';
   if(target.closest('a[href]'))return 'link';
   if(target.closest('.pf-stage'))return 'project';
   return 'default';
  };
  const render=()=>{
   frame=0;
   if(!hasPoint||!media.matches||document.hidden){hide();return}
   node.style.transform='translate3d('+x+'px,'+y+'px,0)';
   node.dataset.mode=mode;
   node.dataset.visible='true';
  };
  const move=(event:PointerEvent)=>{
   if(!media.matches||event.pointerType!=='mouse'||event.buttons!==0){hide();return}
   const target=event.target instanceof Element?event.target:null;
   const next=classify(target);
   if(!next){hide();return}
   x=event.clientX;y=event.clientY;mode=next;hasPoint=true;
   if(!frame)frame=window.requestAnimationFrame(render);
  };
  const out=(event:PointerEvent)=>{if(!event.relatedTarget)hide()};
  const press=(event:PointerEvent)=>{
   if(event.pointerType!=='mouse'||!media.matches){hide();return}
   if(hasPoint)node.dataset.pressed='true';
  };
  const release=()=>node.removeAttribute('data-pressed');
  const keyboard=()=>hide();
  const visibility=()=>{if(document.hidden)hide()};
  document.addEventListener('pointermove',move,{passive:true});
  document.addEventListener('pointerout',out,{passive:true});
  document.addEventListener('pointerdown',press,{passive:true});
  document.addEventListener('pointerup',release,{passive:true});
  document.addEventListener('pointercancel',hide);
  document.addEventListener('keydown',keyboard);
  document.addEventListener('selectionchange',hide);
  document.addEventListener('visibilitychange',visibility);
  window.addEventListener('blur',hide);
  window.addEventListener('scroll',hide,{passive:true,capture:true});
  window.addEventListener('resize',hide,{passive:true});
  media.addEventListener('change',hide);
  return()=>{
   hide();
   document.removeEventListener('pointermove',move);
   document.removeEventListener('pointerout',out);
   document.removeEventListener('pointerdown',press);
   document.removeEventListener('pointerup',release);
   document.removeEventListener('pointercancel',hide);
   document.removeEventListener('keydown',keyboard);
   document.removeEventListener('selectionchange',hide);
   document.removeEventListener('visibilitychange',visibility);
   window.removeEventListener('blur',hide);
   window.removeEventListener('scroll',hide,true);
   window.removeEventListener('resize',hide);
   media.removeEventListener('change',hide);
  };
 },[]);
 return <div className="context-cursor" ref={ref} aria-hidden="true">
  <span className="context-cursor-ring"/><span className="context-cursor-ticks"/>
 </div>;
}
