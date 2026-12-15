import { useEffect, useState, type FormEvent } from 'react';
import { createRoot } from 'react-dom/client';
import { api, ApiError, message, type Account, type AccountView, type Invitation, type Issued, type Page } from './api';
import './access.css';
import { Workspace } from './workspace/Workspace';
import './workspace/experience.css';

const roleLabel=(role:Account['role'])=>role==='ADMIN'?'Administrador':'Colaborador';
const date=(value:string)=>new Date(value).toLocaleString('pt-BR');
function Brand(){return <a className="brand" href="/" aria-label="MozArt — institucional"><img src="/brand/emblem.svg" alt="" width="48" height="48"/><span>MozArt<small>DESIGN · PUBLICIDADE · ESTRATÉGIA</small></span></a>}
function App(){
  const [account,setAccount]=useState<Account|null>(null);
  const [ready,setReady]=useState(false);
  const [error,setError]=useState('');
  const [busy,setBusy]=useState(false);
  const [mode,setMode]=useState<'login'|'invite'|'forgot'|'reset'>('login');
  const [showPassword,setShowPassword]=useState(false);
  const accept=mode==='invite';
  const forgot=mode==='forgot';
  const reset=mode==='reset';
  const newPassword=accept||reset;
  function changeMode(next:typeof mode){setMode(next);setShowPassword(false);setError('');setNotice('');}
  const [notice,setNotice]=useState('');
  const [attempt,setAttempt]=useState(0);
  useEffect(()=>{
    let live=true;
    setReady(false);setError('');
    api<Account>('/auth/me').then(a=>{if(live)setAccount(a)}).catch(e=>{if(live){setAccount(null);if(!(e instanceof ApiError&&e.status===403))setError(message(e))}}).finally(()=>{if(live)setReady(true)});
    return()=>{live=false};
  },[attempt]);
  async function submit(e:FormEvent<HTMLFormElement>){
    e.preventDefault();if(busy)return;setBusy(true);setError('');setNotice('');
    const form=e.currentTarget;const data=new FormData(form);
    try{
      const password=String(data.get('password')??'');
      if(forgot){
        const result=await api<{message:string}>('/auth/password/forgot',{email:data.get('email')});
        form.reset();setShowPassword(false);setMode('reset');setNotice(result.message);
      }else if(reset){
        if(password!==data.get('confirm'))throw new ApiError(400,'As senhas não coincidem.');
        await api<void>('/auth/password/reset',{code:String(data.get('code')??'').trim(),password});
        form.reset();setShowPassword(false);setMode('login');setNotice('Senha redefinida. Entre com a nova senha.');
      }else if(accept){
        if(password!==data.get('confirm'))throw new ApiError(400,'As senhas não coincidem.');
        await api<void>('/auth/accept-invite',{code:String(data.get('code')??'').trim(),password});
        form.reset();setShowPassword(false);setMode('login');setNotice('Convite aceito. Entre com seu e-mail e sua senha.');
      }else{
        const a=await api<Account>('/auth/login',{email:data.get('email'),password});
        form.reset();setShowPassword(false);setAccount(a);
      }
    }catch(e){setError(message(e))}finally{setBusy(false)}
  }
  async function logout(){
    if(busy)return;setBusy(true);setError('');
    try{await api<void>('/auth/logout',{});setAccount(null);setNotice('Sessão encerrada.')}
    catch(e){if(e instanceof ApiError&&e.status===403){setAccount(null)}else setError(message(e))}
    finally{setBusy(false)}
  }
  if(!ready)return <main className="center"><Brand/><p role="status">Verificando sessão…</p></main>;
  if(account)return <Workspace account={account} busy={busy} error={error} onAccount={setAccount} onLogout={logout}
    onExpired={()=>{setAccount(null);setError('Sessão encerrada. Entre novamente.')}} team={<Admin account={account} onExpired={()=>{setAccount(null);setError('Sessão encerrada. Entre novamente.')}}/>}/>;
  return <main className="login">
    <section className="brand-side"><Brand/><div className="intro"><p className="kicker">ESPAÇO INTERNO / MOZART</p><h1>Estratégia que se transforma em <em>resultado.</em></h1><p>O ambiente de trabalho da nossa agência.</p></div><span className="side-foot">DESENVOLVIDO POR ONE WORLD SOFTWARE</span></section>
    <section className="login-side"><div className="login-card"><p className="kicker">MOZART WORKSPACE</p><h2>{forgot?'Recupere seu acesso':reset?'Defina uma nova senha':accept?'Ative seu acesso':'Bem-vindo à MozArt.'}</h2><p className="muted">{forgot?'Informe o e-mail da sua conta.':reset?'Use o código recebido por e-mail.':accept?'Use o código recebido de um administrador.':'Acesse sua conta para continuar.'}</p>
      <form onSubmit={submit} key={mode}>
        {newPassword?<label>{reset?'Código de recuperação':'Código do convite'}<input name="code" required minLength={43} maxLength={43} autoComplete="off"/></label>:<label>E-mail<input name="email" type="email" autoComplete="username" required maxLength={254} placeholder="nome@empresa.com.br"/></label>}
        {!forgot&&<div className="password-control"><label htmlFor="access-password">{newPassword?'Nova senha':'Senha'}</label><div className="password-field"><input id="access-password" name="password" type={showPassword?'text':'password'} autoComplete={newPassword?'new-password':'current-password'} required minLength={newPassword?14:1} maxLength={72}/><button type="button" aria-label={showPassword?'Ocultar senha':'Mostrar senha'} aria-pressed={showPassword} onClick={()=>setShowPassword(v=>!v)}>{showPassword?'Ocultar':'Mostrar'}</button></div></div>}
        {newPassword&&<label>Confirme sua senha<input name="confirm" type="password" autoComplete="new-password" required minLength={14} maxLength={72}/></label>}
        {error&&<p className="error" role="alert">{error}</p>}{notice&&<p className="notice" role="status">{notice}</p>}
        <button className="primary" disabled={busy}>{busy?'Processando…':forgot?'Enviar instruções':reset?'Redefinir senha':accept?'Ativar conta':'Entrar no ambiente'} <span aria-hidden="true">→</span></button>
      </form>
      {mode==='login'?<><button className="text-button" disabled={busy} onClick={()=>changeMode('forgot')}>Esqueci minha senha</button><button className="text-button" disabled={busy} onClick={()=>changeMode('invite')}>Recebi um convite</button></>:<button className="text-button" disabled={busy} onClick={()=>changeMode('login')}>Voltar ao login</button>}
      {forgot&&<button className="text-button" disabled={busy} onClick={()=>changeMode('reset')}>Já tenho um código</button>}
      {reset&&<button className="text-button" disabled={busy} onClick={()=>changeMode('forgot')}>Solicitar novo código</button>}
      {error&&<button className="text-button" onClick={()=>setAttempt(v=>v+1)} disabled={busy}>Verificar sessão novamente</button>}
      <a className="back" href="/">← Voltar ao institucional</a>
    </div></section>
  </main>
}
function Admin({account,onExpired}:{account:Account;onExpired:()=>void}){
  const [users,setUsers]=useState<Page<AccountView>|null>(null);
  const [invites,setInvites]=useState<Page<Invitation>|null>(null);
  const [page,setPage]=useState(0);
  const [invitePage,setInvitePage]=useState(0);
  const [revision,setRevision]=useState(0);
  const [busy,setBusy]=useState(false);
  const [error,setError]=useState('');
  const [notice,setNotice]=useState('');
  const [issued,setIssued]=useState<Issued|null>(null);
  const [pending,setPending]=useState<{label:string;path:string;body:object}|null>(null);
  useEffect(()=>{
    let live=true;setUsers(null);setInvites(null);
    Promise.all([api<Page<AccountView>>('/iam/accounts?page='+page),api<Page<Invitation>>('/iam/invitations?page='+invitePage)])
      .then(([a,b])=>{if(live){setUsers(a);setInvites(b)}})
      .catch(e=>{if(live){setError(message(e));if(e instanceof ApiError&&e.status===403)onExpired()}});
    return()=>{live=false};
  },[page,invitePage,revision]); // parent identity stays fixed while mounted
  async function invite(e:FormEvent<HTMLFormElement>){
    e.preventDefault();if(busy)return;setBusy(true);setError('');setNotice('');setIssued(null);
    const form=e.currentTarget;const data=new FormData(form);
    try{const result=await api<Issued>('/iam/invitations',{email:data.get('email'),displayName:data.get('displayName'),role:data.get('role')});setIssued(result);form.reset();setInvitePage(0);setRevision(v=>v+1)}
    catch(e){setError(message(e));if(e instanceof ApiError&&e.status===403)onExpired()}finally{setBusy(false)}
  }
  async function mutate(){
    if(!pending||busy)return;setBusy(true);setError('');setNotice('');setIssued(null);
    try{await api<void>(pending.path,pending.body);setNotice('Operação concluída.');setPending(null);setRevision(v=>v+1)}
    catch(e){setError(message(e));if(e instanceof ApiError&&e.status===403)onExpired()}finally{setBusy(false)}
  }
  return <>
    <div className="section-heading"><div><p className="kicker">IDENTIDADE & ACESSO</p><h2>Equipe MozArt</h2></div><button className="secondary" disabled={busy} onClick={()=>{setError('');setRevision(v=>v+1)}}>Atualizar</button></div>
    {error&&<p className="error" role="alert">{error}</p>}{notice&&<p className="notice" role="status">{notice}</p>}
    <section className="panel"><h3>Convidar integrante</h3><p className="muted">Crie um convite individual. O integrante define a própria senha. Reemitir invalida o código anterior.</p>
      <form className="invite-form" onSubmit={invite}><label>Nome<input name="displayName" required maxLength={120}/></label><label>E-mail<input name="email" type="email" required maxLength={254}/></label><label>Perfil<select name="role" defaultValue="STAFF"><option value="STAFF">Colaborador</option><option value="ADMIN">Administrador</option></select></label><button className="primary" disabled={busy}>Gerar convite</button></form>
      {issued&&<div className="secret" role="status"><strong>Convite emitido — disponível apenas agora</strong><p>Entregue por um canal privado ao destinatário confirmado. Válido até {date(issued.expiresAt)}.</p><input readOnly aria-label="Código do convite" value={issued.code} onFocus={e=>e.currentTarget.select()}/><div className="actions"><button className="secondary" onClick={async()=>{try{await navigator.clipboard.writeText(issued.code);setNotice('Código copiado.')}catch{setNotice('Selecione o código e copie manualmente.')}}}>Copiar</button><button className="text-button" onClick={()=>setIssued(null)}>Ocultar código</button></div></div>}
    </section>
    {pending&&<section className="panel confirm" aria-label="Confirmar alteração"><strong>{pending.label}</strong><p>Confirme a alteração antes de continuar.</p><div className="actions"><button className="primary" disabled={busy} onClick={mutate}>Confirmar</button><button className="secondary" disabled={busy} onClick={()=>setPending(null)}>Cancelar</button></div></section>}
    <section className="panel"><h3>Contas cadastradas</h3>{!users?<p role="status">Carregando contas…</p>:users.items.length===0?<p>Nenhuma conta nesta página.</p>:<div className="records">{users.items.map(u=><article className="record" key={u.id}><div><strong>{u.displayName}{u.id===account.id?' (você)':''}</strong><small>{u.email}</small><span className="tag">{roleLabel(u.role)} · {u.active?'Ativa':'Inativa'}</span></div><div className="actions">{u.id!==account.id&&<button className="secondary" disabled={busy} onClick={()=>setPending({label:(u.active?'Inativar ':'Reativar ')+u.displayName,path:'/iam/accounts/'+u.id+'/state',body:{active:!u.active}})}>{u.active?'Inativar':'Reativar'}</button>}{u.id!==account.id&&<button className="secondary" disabled={busy} onClick={()=>setPending({label:'Revogar sessões de '+u.displayName,path:'/iam/accounts/'+u.id+'/revoke-sessions',body:{}})}>Revogar sessões</button>}</div></article>)}</div>}
      <div className="pagination"><button className="secondary" disabled={page===0||busy} onClick={()=>setPage(v=>v-1)}>Anterior</button><span>Página {page+1}</span><button className="secondary" disabled={!users?.hasMore||busy} onClick={()=>setPage(v=>v+1)}>Próxima</button></div>
    </section>
    <section className="panel"><h3>Convites pendentes</h3>{!invites?<p role="status">Carregando convites…</p>:invites.items.length===0?<p>Nenhum convite ativo nesta página.</p>:<div className="records">{invites.items.map(i=><article className="record" key={i.id}><div><strong>{i.displayName}</strong><small>{i.email} · {roleLabel(i.role)}</small><small>Expira: {date(i.expiresAt)}</small></div><button className="secondary" disabled={busy} onClick={()=>setPending({label:'Cancelar convite de '+i.displayName,path:'/iam/invitations/'+i.id+'/cancel',body:{}})}>Cancelar convite</button></article>)}</div>}
      <div className="pagination"><button className="secondary" disabled={invitePage===0||busy} onClick={()=>setInvitePage(v=>v-1)}>Anterior</button><span>Página {invitePage+1}</span><button className="secondary" disabled={!invites?.hasMore||busy} onClick={()=>setInvitePage(v=>v+1)}>Próxima</button></div>
    </section>
  </>
}
createRoot(document.getElementById('root')!).render(<App/>);
