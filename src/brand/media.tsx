import { useEffect, useState, type ReactNode } from 'react';

type PremiumName = 'emblem.webp' | 'wordmark.webp' | 'hero-scene.webp' | 'studio.webp' | 'mise-concept.webp' | 'ows-concept.webp' | 'eversa-concept.webp';
const base = '/brand/media/';
export function usePremiumMedia() {
  const [ready,setReady]=useState(false);
  useEffect(()=>{
    const controller=new AbortController();
    fetch(base+'manifest.json',{signal:controller.signal,cache:'no-cache'})
      .then(res=>res.ok?res.json():null)
      .then(data=>{if(!controller.signal.aborted && data?.ready===true)setReady(true)})
      .catch(()=>{});
    return ()=>controller.abort();
  },[]);
  return ready;
}
export function PremiumImage({name,alt,className,width,height,loading='eager',fallback=null}:{name:PremiumName;alt:string;className?:string;width:number;height:number;loading?:'eager'|'lazy';fallback?:ReactNode}){
  const [failed,setFailed]=useState(false);
  if(failed)return <>{fallback}</>;
  return <img className={className} src={base+name} alt={alt} width={width} height={height} loading={loading} decoding="async" onError={()=>setFailed(true)}/>;
}
