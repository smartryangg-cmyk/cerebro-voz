export const PAGINA = /* html */ `<!doctype html>
<html lang="pt-BR"><head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="robots" content="noindex,nofollow"><meta name="theme-color" content="#0f0f14">
<title>Cérebro · minhas ideias</title>
<style>
:root{--bg:#f6f5fb;--card:#fff;--line:#e6e3f0;--tx:#17151f;--tx2:#5d5a6b;--ac:#6b4dff;--ac2:#efeaff;--ok:#16a34a;--warn:#b45309;--err:#dc2626;color-scheme:light}
@media (prefers-color-scheme:dark){:root:not([data-t=claro]){--bg:#0f0f14;--card:#1a1a22;--line:#2a2a36;--tx:#f2f1f7;--tx2:#a09eb0;--ac:#9b85ff;--ac2:#2a2442;--ok:#4ade80;--warn:#fbbf24;--err:#f87171;color-scheme:dark}}
:root[data-t=escuro]{--bg:#0f0f14;--card:#1a1a22;--line:#2a2a36;--tx:#f2f1f7;--tx2:#a09eb0;--ac:#9b85ff;--ac2:#2a2442;--ok:#4ade80;--warn:#fbbf24;--err:#f87171;color-scheme:dark}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--tx);font:15px/1.55 system-ui,-apple-system,Segoe UI,Roboto,sans-serif}
header{position:sticky;top:0;z-index:5;display:flex;gap:10px;align-items:center;padding:12px 16px;background:var(--bg);border-bottom:1px solid var(--line)}
h1{font-size:18px;margin:0;display:flex;gap:8px;align-items:center}h1 span{color:var(--ac)}
.sp{flex:1}button,.bt{font:inherit;border:1px solid var(--line);background:var(--card);color:var(--tx);border-radius:10px;padding:8px 12px;cursor:pointer;text-decoration:none}
button:hover,.bt:hover{border-color:var(--ac)}button.pri{background:var(--ac);border-color:var(--ac);color:#fff}button.perigo{color:var(--err)}
main{display:grid;grid-template-columns:340px 1fr;min-height:calc(100vh - 57px)}
aside{border-right:1px solid var(--line);padding:12px;overflow:auto;max-height:calc(100vh - 57px);position:sticky;top:57px}
.busca{width:100%;padding:10px 12px;border-radius:10px;border:1px solid var(--line);background:var(--card);color:var(--tx);font:inherit;outline:none}.busca:focus{border-color:var(--ac)}
.tags{display:flex;flex-wrap:wrap;gap:6px;margin:10px 0}.tag{font-size:12px;padding:3px 9px;border-radius:99px;background:var(--ac2);color:var(--ac);cursor:pointer;border:1px solid transparent}.tag.on{border-color:var(--ac)}
.item{padding:10px 12px;border-radius:12px;cursor:pointer;border:1px solid transparent}.item:hover{background:var(--card)}.item.on{background:var(--card);border-color:var(--ac)}
.item b{display:block;font-weight:600}.item small{color:var(--tx2);display:block;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.st{font-size:11px;padding:1px 7px;border-radius:99px;margin-left:6px;vertical-align:1px}.st.fila,.st.transcrevendo{background:var(--ac2);color:var(--warn)}.st.erro{background:var(--ac2);color:var(--err)}
section{padding:24px clamp(16px,4vw,48px);max-width:860px}
.nota h2{font-size:26px;line-height:1.25;margin:0 0 6px;outline:none}.meta{color:var(--tx2);font-size:13px;margin-bottom:14px}
.resumo{border-left:3px solid var(--ac);padding:4px 12px;color:var(--tx2);margin:0 0 16px}
.texto{white-space:pre-wrap;outline:none;border-radius:8px;padding:2px}.texto[contenteditable=true],h2[contenteditable=true]{background:var(--card);box-shadow:0 0 0 1px var(--ac)}
a.wl{color:var(--ac);text-decoration:none;border-bottom:1px dashed var(--ac);cursor:pointer}
.box{background:var(--card);border:1px solid var(--line);border-radius:14px;padding:14px 16px;margin-top:18px}.box h3{margin:0 0 8px;font-size:14px;color:var(--tx2);font-weight:600}
.box li{margin:4px 0}.acoes{display:flex;gap:8px;flex-wrap:wrap;margin-top:16px}
details summary{cursor:pointer;color:var(--tx2)}audio{width:100%;margin-top:10px}
#grafo{width:100%;height:calc(100vh - 160px);background:var(--card);border:1px solid var(--line);border-radius:14px;touch-action:none}
.vazio{color:var(--tx2);text-align:center;padding:60px 20px}
.modal{position:fixed;inset:0;background:#0008;display:none;place-items:center;z-index:20}.modal.on{display:grid}.modal>div{background:var(--card);border-radius:16px;padding:20px;max-width:360px;width:90%;border:1px solid var(--line)}
.uso{font-size:12px;color:var(--tx2)}
@media (max-width:760px){main{grid-template-columns:1fr}aside{position:static;max-height:none;border-right:0}main.lendo aside{display:none}main:not(.lendo) section{display:none}.voltar{display:inline-block!important}}
.voltar{display:none}
</style></head><body>
<header><h1>🧠 <span>Cérebro</span></h1><div class="sp"></div>
<button id="bGrafo" title="Ver o mapa de ligações">Mapa</button><button id="bZip" title="Baixar para o Obsidian">Obsidian</button><button id="bTema" title="Tema claro/escuro">◐</button></header>
<main id="main"><aside>
<input class="busca" id="q" placeholder="Buscar nas ideias…" autocomplete="off">
<div class="tags" id="tags"></div><div id="lista"></div><p class="uso" id="uso"></p></aside>
<section id="ver"><div class="vazio" id="msg">Carregando…</div></section></main>
<div class="modal" id="modal"><div><p id="mTx"></p><div class="acoes" style="justify-content:flex-end"><button id="mNao">Cancelar</button><button class="pri" id="mSim">Confirmar</button></div></div></div>
<script>
const h=new URLSearchParams(location.hash.slice(1));if(h.get('t')){localStorage.t=h.get('t');history.replaceState(0,'',location.pathname)}
const T=localStorage.t||'';const $=s=>document.querySelector(s);
const tema=localStorage.tema;if(tema)document.documentElement.dataset.t=tema;
$('#bTema').onclick=()=>{const e=matchMedia('(prefers-color-scheme:dark)').matches;const at=document.documentElement.dataset.t||(e?'escuro':'claro');const n=at==='escuro'?'claro':'escuro';document.documentElement.dataset.t=n;localStorage.tema=n};
let D={notas:[],ligacoes:[]},sel=null,tagSel=null,modoGrafo=false;
const api=(p,o={})=>fetch(p,{...o,headers:{...(o.headers||{}),authorization:'Bearer '+T}}).then(r=>{if(r.status===401)throw 401;return r.json()});
const esc=s=>String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const quando=ms=>{const d=(Date.now()-ms)/6e4;if(d<1)return'agora';if(d<60)return'há '+Math.round(d)+' min';if(d<1440)return'há '+Math.round(d/60)+' h';return new Date(ms).toLocaleDateString('pt-BR',{day:'2-digit',month:'short'})};
const rot={fila:'na fila',transcrevendo:'transcrevendo',erro:'erro'};
function confirmar(t){return new Promise(r=>{$('#mTx').textContent=t;$('#modal').classList.add('on');$('#mSim').onclick=()=>{$('#modal').classList.remove('on');r(true)};$('#mNao').onclick=()=>{$('#modal').classList.remove('on');r(false)}})}
async function carregar(){try{D=await api('/api/notas')}catch(e){$('#msg').innerHTML=e===401?'No celular com o app Cérebro instalado, toque em <a class="bt" style="border-color:var(--ac);color:var(--ac)" href="cerebro://config?url='+encodeURIComponent(location.origin)+'">Conectar o app</a>. Depois, para ver suas notas, use <b>“Abrir meu segundo cérebro”</b> no app.':'Sem conexão.';return}
lista();if(sel&&!modoGrafo)abrir(sel,true);else if(!sel&&!modoGrafo)$('#msg').textContent=D.notas.length?'Escolha uma ideia na lista.':'Nenhuma ideia ainda. Grave a primeira pelo app.';
$('#uso').textContent=D.notas.length+' ideias · IA hoje: '+Math.round(D.usoHoje)+' de '+D.limite+' (grátis)';
if(D.notas.some(n=>n.status!=='pronta'&&n.status!=='erro'))setTimeout(carregar,8000)}
function lista(){const q=$('#q').value.toLowerCase().normalize('NFD').replace(/\\p{M}/gu,'');const cont={};D.notas.forEach(n=>n.tags.forEach(t=>cont[t]=(cont[t]||0)+1));
$('#tags').innerHTML=Object.entries(cont).sort((a,b)=>b[1]-a[1]).slice(0,30).map(([t,c])=>'<span class="tag'+(t===tagSel?' on':'')+'" data-t="'+esc(t)+'">#'+esc(t)+' '+c+'</span>').join('');
const ns=D.notas.filter(n=>(!tagSel||n.tags.includes(tagSel))&&(!q||(n.titulo+' '+n.texto+' '+n.transcricao+' '+n.tags.join(' ')).toLowerCase().normalize('NFD').replace(/\\p{M}/gu,'').includes(q)));
$('#lista').innerHTML=ns.map(n=>'<div class="item'+(n.id===sel?' on':'')+'" data-id="'+n.id+'"><b>'+esc(n.titulo||'Ideia nova')+(n.status!=='pronta'?'<span class="st '+n.status+'">'+rot[n.status]+'</span>':'')+'</b><small>'+quando(n.gravada_em)+' · '+esc(n.resumo||'')+'</small></div>').join('')||'<p class="uso">Nada encontrado.</p>'}
$('#tags').onclick=e=>{const t=e.target.dataset.t;if(!t)return;tagSel=tagSel===t?null:t;lista()};
$('#q').oninput=lista;$('#lista').onclick=e=>{const i=e.target.closest('.item');if(i){modoGrafo=false;abrir(i.dataset.id)}};
const titulo=id=>(D.notas.find(n=>n.id===id)||{}).titulo||'?';
function linkar(txt){const por={};D.notas.forEach(n=>{if(n.titulo)por[n.titulo.toLowerCase()]=n.id});return esc(txt).replace(/\\[\\[([^\\]]+)\\]\\]/g,(m,t)=>por[t.toLowerCase()]?'<a class="wl" data-id="'+por[t.toLowerCase()]+'">'+t+'</a>':m)}
function abrir(id,silencioso){sel=id;const n=D.notas.find(x=>x.id===id);if(!n)return;$('#main').classList.add('lendo');lista();
const sai=D.ligacoes.filter(l=>l.de===id),ent=D.ligacoes.filter(l=>l.para===id&&!sai.some(s=>s.para===l.de));
const lig=[...sai.map(l=>[l.para,l.motivo]),...ent.map(l=>[l.de,l.motivo])];
$('#ver').innerHTML='<button class="voltar" id="volta">← Ideias</button><div class="nota"><h2 id="tit">'+esc(n.titulo||'Ideia nova')+'</h2><div class="meta">'+new Date(n.gravada_em).toLocaleString('pt-BR',{dateStyle:'medium',timeStyle:'short'})+' · '+Math.max(1,Math.round(n.duracao_ms/1000))+' s'+(n.tags.length?' · '+n.tags.map(t=>'#'+esc(t)).join(' '):'')+'</div>'
+(n.status!=='pronta'?'<div class="box"><b>'+(n.status==='erro'?'Não consegui transcrever.':'Transcrevendo…')+'</b> '+esc(n.erro||'')+'</div>':'')
+(n.resumo?'<p class="resumo">'+esc(n.resumo)+'</p>':'')+'<div class="texto" id="tx">'+linkar(n.texto||n.transcricao||'')+'</div>'
+(lig.length?'<div class="box"><h3>Ligada a</h3><ul>'+lig.map(([o,m])=>'<li><a class="wl" data-id="'+o+'">'+esc(titulo(o))+'</a> <span class="uso">'+esc(m||'')+'</span></li>').join('')+'</ul></div>':'')
+'<div class="box"><details><summary>Áudio e transcrição original</summary><audio controls preload="none" src="/api/notas/'+id+'/audio?t='+encodeURIComponent(T)+'"></audio><p class="uso" style="white-space:pre-wrap">'+esc(n.transcricao||'')+'</p></details></div>'
+'<div class="acoes"><button id="ed">Editar</button>'+(n.status==='erro'||n.status==='pronta'?'<button id="rp">Refazer com IA</button>':'')+'<button class="perigo" id="del">Apagar</button></div></div>';
if(!silencioso)scrollTo(0,0);
$('#volta').onclick=()=>{$('#main').classList.remove('lendo');sel=null;lista()};
$('#ver').querySelectorAll('a.wl').forEach(a=>a.onclick=()=>abrir(a.dataset.id));
$('#ed').onclick=async()=>{const t=$('#tit'),x=$('#tx');if(t.contentEditable!=='true'){t.contentEditable=x.contentEditable='true';x.textContent=n.texto||n.transcricao||'';x.focus();$('#ed').textContent='Salvar';$('#ed').className='pri'}else{await api('/api/notas/'+id,{method:'PATCH',headers:{'content-type':'application/json'},body:JSON.stringify({titulo:t.textContent,texto:x.innerText})});carregar()}};
const rp=$('#rp');if(rp)rp.onclick=async()=>{if(await confirmar('Refazer o título, as tags e as ligações desta ideia com IA?')){await api('/api/notas/'+id+'/reprocessar',{method:'POST'});carregar()}};
$('#del').onclick=async()=>{if(await confirmar('Apagar esta ideia e o áudio dela? Não dá para desfazer.')){await api('/api/notas/'+id,{method:'DELETE'});sel=null;$('#main').classList.remove('lendo');carregar()}}}
$('#bZip').onclick=()=>location.href='/api/export.zip?t='+encodeURIComponent(T);
$('#bGrafo').onclick=()=>{modoGrafo=!modoGrafo;if(!modoGrafo){sel?abrir(sel):($('#ver').innerHTML='<div class="vazio">Escolha uma ideia na lista.</div>');return}$('#main').classList.add('lendo');$('#ver').innerHTML='<button class="voltar" onclick="document.getElementById(\\'main\\').classList.remove(\\'lendo\\')">← Ideias</button><canvas id="grafo"></canvas><p class="uso">Toque numa bolinha para abrir a ideia.</p>';grafo()};
function grafo(){const c=$('#grafo'),r=devicePixelRatio||1,W=c.clientWidth,H=c.clientHeight;c.width=W*r;c.height=H*r;const g=c.getContext('2d');g.scale(r,r);
const ns=D.notas.filter(n=>n.status==='pronta').map((n,i)=>({n,x:W/2+Math.cos(i)*W/3*Math.random(),y:H/2+Math.sin(i)*H/3*Math.random(),vx:0,vy:0}));const ix={};ns.forEach(o=>ix[o.n.id]=o);
const es=D.ligacoes.filter(l=>ix[l.de]&&ix[l.para]);const cs=getComputedStyle(document.documentElement);let passos=0;
function tick(){for(const a of ns){for(const b of ns){if(a===b)continue;const dx=a.x-b.x,dy=a.y-b.y,d2=dx*dx+dy*dy+.01,f=900/d2;a.vx+=dx*f/Math.sqrt(d2);a.vy+=dy*f/Math.sqrt(d2)}a.vx+=(W/2-a.x)*.002;a.vy+=(H/2-a.y)*.002}
for(const e of es){const a=ix[e.de],b=ix[e.para],dx=b.x-a.x,dy=b.y-a.y,d=Math.hypot(dx,dy)||1,f=(d-90)*.01;a.vx+=dx/d*f;a.vy+=dy/d*f;b.vx-=dx/d*f;b.vy-=dy/d*f}
for(const a of ns){a.vx*=.6;a.vy*=.6;a.x=Math.max(20,Math.min(W-20,a.x+a.vx));a.y=Math.max(20,Math.min(H-20,a.y+a.vy))}
g.clearRect(0,0,W,H);g.strokeStyle=cs.getPropertyValue('--line');g.lineWidth=1.5;for(const e of es){g.beginPath();g.moveTo(ix[e.de].x,ix[e.de].y);g.lineTo(ix[e.para].x,ix[e.para].y);g.stroke()}
g.font='12px system-ui';for(const a of ns){const k=es.filter(e=>e.de===a.n.id||e.para===a.n.id).length;g.fillStyle=cs.getPropertyValue('--ac');g.beginPath();g.arc(a.x,a.y,5+k*2,0,7);g.fill();g.fillStyle=cs.getPropertyValue('--tx2');g.fillText((a.n.titulo||'').slice(0,28),a.x+8+k*2,a.y+4)}
if(++passos<300&&modoGrafo)requestAnimationFrame(tick)}tick();
c.onclick=ev=>{const b=c.getBoundingClientRect(),x=ev.clientX-b.left,y=ev.clientY-b.top;const o=ns.find(a=>Math.hypot(a.x-x,a.y-y)<14);if(o){modoGrafo=false;abrir(o.n.id)}}}
carregar();
</script></body></html>`;
