export type Account = { id:string; email:string; displayName:string; role:'ADMIN'|'STAFF' };
export type AccountView = Account & { active:boolean; createdAt:string };
export type Invitation = { id:string; email:string; displayName:string; role:'ADMIN'|'STAFF'; expiresAt:string };
export type Issued = { id:string; code:string; expiresAt:string };
export type Page<T> = { items:T[]; hasMore:boolean };
export class ApiError extends Error {
  constructor(public readonly status:number, message:string) { super(message); }
}
export async function api<T>(path:string, body?:object, timeoutMs=15000):Promise<T> {
  const base='/api/v1';
  const options:RequestInit={ credentials:'same-origin', cache:'no-store', headers:{Accept:'application/json'}, signal:AbortSignal.timeout(timeoutMs) };
  if(body!==undefined) {
    const csrfResponse=await fetch(base+'/auth/csrf', {credentials:'same-origin',cache:'no-store',signal:AbortSignal.timeout(15000)});
    if(!csrfResponse.ok) throw new ApiError(csrfResponse.status,'Não foi possível iniciar a operação com segurança.');
    const csrf=await csrfResponse.json() as {headerName:string;token:string};
    options.method='POST';
    options.headers={Accept:'application/json','Content-Type':'application/json',[csrf.headerName]:csrf.token};
    options.body=JSON.stringify(body);
  }
  const response=await fetch(base+path,options);
  if(!response.ok) {
    const data=await response.json().catch(()=>null) as {detail?:unknown}|null;
    const fallback=response.status===403?'Acesso negado ou sessão encerrada.':response.status===429?'Muitas tentativas. Aguarde alguns minutos.':response.status===401?'E-mail ou senha inválidos.':'Não foi possível concluir a operação.';
    throw new ApiError(response.status,response.status<500&&typeof data?.detail==='string'?data.detail:fallback);
  }
  if(response.status===204) return undefined as T;
  return await response.json() as T;
}
export function message(error:unknown) {
  return error instanceof ApiError?error.message:'Serviço indisponível. Verifique a conexão e tente novamente.';
}
