// Cérebro: recebe áudios de ideias do app Android, transcreve com Workers AI,
// organiza (título, tags, resumo) e liga as notas parecidas. Tudo dentro do plano.
import { PAGINA } from './pagina';
import { zipStore } from './zip';

export interface Env {
  DB: D1Database;
  AUDIOS: R2Bucket;
  COFRE: R2Bucket; // pasta que o Obsidian sincroniza (plugin Remotely Save, S3/R2)
  AI: Ai;
  LIMITE_DIARIO_NEURONIOS: string;
  CONTEXTO_DONO?: string; // opcional: quem é você, para a IA ligar melhor as ideias // teto só deste app, abaixo dos 10 mil grátis/dia da conta
}

const WHISPER = '@cf/openai/whisper-large-v3-turbo';
const EMBED = '@cf/baai/bge-m3';
const LLM = '@cf/meta/llama-3.3-70b-instruct-fp8-fast';
// Neurônios (tabela de preços da Cloudflare): whisper turbo ~46,63/min de áudio;
// llama 3.3 70B fast: 26.668/M tokens de entrada e 204.805/M de saída; bge-m3 1.075/M.
const N_WHISPER_MIN = 46.63, N_LLM_IN = 26668 / 1e6, N_LLM_OUT = 204805 / 1e6, N_EMBED = 1075 / 1e6;
const TRAVA_MS = 10 * 60 * 1000;
const MAX_TENTATIVAS = 6;

const json = (d: unknown, s = 200) =>
  new Response(JSON.stringify(d), { status: s, headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' } });

async function sha256(t: string) {
  const b = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(t));
  return [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, '0')).join('');
}

async function autorizado(req: Request, env: Env, url: URL) {
  const h = req.headers.get('authorization') || '';
  const t = h.startsWith('Bearer ') ? h.slice(7) : url.searchParams.get('t') || '';
  if (!t || t.length < 20) return false;
  const r = await env.DB.prepare('SELECT 1 FROM tokens WHERE hash = ?').bind(await sha256(t)).first();
  return !!r;
}

const hoje = () => new Date().toISOString().slice(0, 10); // zera às 00:00 UTC, igual à cota grátis
async function usoHoje(env: Env) {
  const r = await env.DB.prepare('SELECT neuronios FROM uso_ia WHERE dia = ?').bind(hoje()).first<{ neuronios: number }>();
  return r?.neuronios || 0;
}
async function somarUso(env: Env, n: number) {
  await env.DB.prepare('INSERT INTO uso_ia (dia, neuronios) VALUES (?, ?) ON CONFLICT(dia) DO UPDATE SET neuronios = neuronios + excluded.neuronios')
    .bind(hoje(), n).run();
}

export default {
  async fetch(req: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    const url = new URL(req.url);
    const p = url.pathname;
    if (p === '/' || p === '/index.html')
      return new Response(PAGINA, { headers: { 'content-type': 'text/html; charset=utf-8', 'cache-control': 'no-store', 'x-frame-options': 'DENY', 'referrer-policy': 'no-referrer' } });
    if (p === '/saude') return json({ ok: true });
    if (!p.startsWith('/api/')) return new Response('Não encontrado', { status: 404 });

    // Pareamento: o app cria o próprio token no celular e registra uma vez.
    // Só funciona enquanto config.parear = '1'; depois do primeiro aparelho, fecha sozinho.
    if (p === '/api/parear' && req.method === 'POST') {
      const b = await req.json<any>().catch(() => ({}));
      const token = String(b?.token || '');
      if (token.length < 32 || token.length > 200) return json({ erro: 'token inválido' }, 400);
      const fechou = await env.DB.prepare("UPDATE config SET valor = '0' WHERE chave = 'parear' AND valor = '1'").run();
      if (!fechou.meta.changes) return json({ erro: 'pareamento fechado' }, 403);
      await env.DB.prepare('INSERT OR IGNORE INTO tokens (hash, nome, criado_em) VALUES (?, ?, ?)')
        .bind(await sha256(token), String(b?.aparelho || 'celular').slice(0, 60), Date.now()).run();
      return json({ ok: true });
    }
    if (!(await autorizado(req, env, url))) return json({ erro: 'não autorizado' }, 401);

    // Upload de uma ideia (WAV do app). Repetir o mesmo id não duplica.
    if (p === '/api/ideias' && req.method === 'POST') {
      const id = (req.headers.get('x-ideia-id') || '').toLowerCase();
      if (!/^[0-9a-f-]{8,64}$/.test(id)) return json({ erro: 'id inválido' }, 400);
      const existe = await env.DB.prepare('SELECT status FROM ideias WHERE id = ?').bind(id).first();
      if (existe) return json({ id, status: existe.status, repetida: true }, 409);
      const corpo = await req.arrayBuffer();
      if (corpo.byteLength < 1000) return json({ erro: 'áudio vazio' }, 400);
      const tipo = req.headers.get('content-type') || 'audio/wav';
      const key = `audios/${id}.${tipo.includes('wav') ? 'wav' : 'm4a'}`;
      await env.AUDIOS.put(key, corpo, { httpMetadata: { contentType: tipo } });
      const agora = Date.now();
      const gravada = Number(req.headers.get('x-gravada-em')) || agora;
      const dur = Number(req.headers.get('x-duracao-ms')) || 0;
      await env.DB.prepare('INSERT INTO ideias (id, gravada_em, recebida_em, duracao_ms, audio_key, status, atualizada_em) VALUES (?, ?, ?, ?, ?, ?, ?)')
        .bind(id, gravada, agora, dur, key, 'fila', agora).run();
      if (dur < 90_000) ctx.waitUntil(processar(env, id).catch(() => {}));
      return json({ id, status: 'fila' });
    }

    if (p === '/api/ideias' && req.method === 'GET') {
      const lim = Math.min(Number(url.searchParams.get('limit')) || 30, 200);
      const { results } = await env.DB.prepare('SELECT id, titulo, resumo, status, gravada_em, duracao_ms FROM ideias ORDER BY gravada_em DESC LIMIT ?').bind(lim).all();
      return json({ ideias: results.map((r: any) => ({ id: r.id, titulo: r.titulo || '', resumo: r.resumo || '', status: r.status, gravadaEm: r.gravada_em, duracaoMs: r.duracao_ms })) });
    }

    // Tudo para a página do segundo cérebro.
    if (p === '/api/notas' && req.method === 'GET') {
      const { results: notas } = await env.DB.prepare('SELECT id, titulo, resumo, texto, transcricao, tags, status, gravada_em, duracao_ms, erro FROM ideias ORDER BY gravada_em DESC').all();
      const { results: lig } = await env.DB.prepare('SELECT de, para, motivo FROM ligacoes').all();
      return json({ notas: notas.map((n: any) => ({ ...n, tags: safeArr(n.tags) })), ligacoes: lig, usoHoje: await usoHoje(env), limite: Number(env.LIMITE_DIARIO_NEURONIOS) });
    }

    const m = p.match(/^\/api\/notas\/([0-9a-f-]{8,64})(\/audio|\/reprocessar)?$/);
    if (m) {
      const id = m[1];
      const n = await env.DB.prepare('SELECT * FROM ideias WHERE id = ?').bind(id).first<any>();
      if (!n) return json({ erro: 'não existe' }, 404);
      if (m[2] === '/audio') {
        const o = await env.AUDIOS.get(n.audio_key);
        if (!o) return json({ erro: 'áudio não encontrado' }, 404);
        return new Response(o.body, { headers: { 'content-type': o.httpMetadata?.contentType || 'audio/wav', 'cache-control': 'private, max-age=3600' } });
      }
      if (m[2] === '/reprocessar' && req.method === 'POST') {
        await env.DB.prepare("UPDATE ideias SET status = 'fila', tentativas = 0, erro = NULL, atualizada_em = ? WHERE id = ?").bind(Date.now(), id).run();
        ctx.waitUntil(processar(env, id).catch(() => {}));
        return json({ ok: true });
      }
      if (req.method === 'PATCH') {
        const b = await req.json<any>().catch(() => ({}));
        const titulo = typeof b.titulo === 'string' ? b.titulo.trim().slice(0, 120) : n.titulo;
        const texto = typeof b.texto === 'string' ? b.texto.slice(0, 50000) : n.texto;
        const tags = Array.isArray(b.tags) ? JSON.stringify(b.tags.map(limparTag).filter(Boolean).slice(0, 12)) : n.tags;
        await env.DB.prepare('UPDATE ideias SET titulo = ?, texto = ?, tags = ?, atualizada_em = ? WHERE id = ?').bind(titulo, texto, tags, Date.now(), id).run();
        ctx.waitUntil(sincronizarCofre(env).catch(() => {}));
        return json({ ok: true });
      }
      if (req.method === 'DELETE') {
        await env.AUDIOS.delete(n.audio_key);
        await env.DB.batch([
          env.DB.prepare('DELETE FROM ligacoes WHERE de = ? OR para = ?').bind(id, id),
          env.DB.prepare('DELETE FROM ideias WHERE id = ?').bind(id),
        ]);
        ctx.waitUntil(sincronizarCofre(env).catch(() => {}));
        return json({ ok: true });
      }
      return json({ ...n, tags: safeArr(n.tags), embedding: undefined });
    }

    // Cofre do Obsidian: um .md por ideia, com [[ligações]].
    if (p === '/api/export.zip') {
      const { results: notas } = await env.DB.prepare("SELECT id, titulo, resumo, texto, transcricao, tags, gravada_em FROM ideias WHERE status = 'pronta' ORDER BY gravada_em").all<any>();
      const { results: lig } = await env.DB.prepare('SELECT de, para, motivo FROM ligacoes').all<any>();
      const nomes = nomesUnicos(notas);
      const arquivos = notas.map((n) => ({ nome: `Cérebro/${nomes.get(n.id)}.md`, dados: new TextEncoder().encode(markdown(n, lig, nomes)) }));
      return new Response(zipStore(arquivos), { headers: { 'content-type': 'application/zip', 'content-disposition': `attachment; filename="cerebro-${hoje()}.zip"` } });
    }

    return json({ erro: 'rota desconhecida' }, 404);
  },

  // A cada minuto: processa a próxima ideia na fila (áudios longos e reenvios).
  async scheduled(_c: ScheduledController, env: Env, ctx: ExecutionContext) {
    const limite = Date.now() - TRAVA_MS;
    const r = await env.DB.prepare(
      "SELECT id FROM ideias WHERE (status = 'fila' OR (status = 'transcrevendo' AND atualizada_em < ?)) AND tentativas < ? ORDER BY gravada_em LIMIT 1"
    ).bind(limite, MAX_TENTATIVAS).first<{ id: string }>();
    if (r) ctx.waitUntil(processar(env, r.id).catch(() => {}));
    // De 15 em 15 minutos confere o cofre do Obsidian (cobre qualquer escrita perdida).
    else if (new Date(_c.scheduledTime).getUTCMinutes() % 15 === 0) ctx.waitUntil(sincronizarCofre(env).catch(() => {}));
  },
};

function safeArr(s: any): string[] {
  try { const a = JSON.parse(s || '[]'); return Array.isArray(a) ? a : []; } catch { return []; }
}
const limparTag = (t: any) => String(t || '').toLowerCase().replace(/^#/, '').trim().replace(/\s+/g, '-').replace(/[^\p{L}\p{N}_-]/gu, '').slice(0, 40);

async function processar(env: Env, id: string) {
  const agora = Date.now();
  // Trava: só um processamento por ideia.
  const pegou = await env.DB.prepare(
    "UPDATE ideias SET status = 'transcrevendo', tentativas = tentativas + 1, atualizada_em = ? WHERE id = ? AND (status = 'fila' OR (status = 'transcrevendo' AND atualizada_em < ?)) AND tentativas < ?"
  ).bind(agora, id, agora - TRAVA_MS, MAX_TENTATIVAS).run();
  if (!pegou.meta.changes) return;
  const n = await env.DB.prepare('SELECT * FROM ideias WHERE id = ?').bind(id).first<any>();
  try {
    const limite = Number(env.LIMITE_DIARIO_NEURONIOS) || 6000;
    const previsto = (n.duracao_ms / 60000) * N_WHISPER_MIN + 250;
    if ((await usoHoje(env)) + previsto > limite) {
      // Sem gastar além do grátis: espera o dia virar (00:00 UTC = 21h em Brasília).
      await env.DB.prepare("UPDATE ideias SET status = 'fila', tentativas = tentativas - 1, erro = 'Limite grátis do dia: continua após 21h', atualizada_em = ? WHERE id = ?").bind(Date.now(), id).run();
      return;
    }

    let transcricao: string = n.transcricao || '';
    if (!transcricao) {
      const o = await env.AUDIOS.get(n.audio_key);
      if (!o) throw new Error('áudio sumiu');
      const buf = new Uint8Array(await o.arrayBuffer());
      const partes = partesWav(buf, 60);
      let anterior = '';
      const textos: string[] = [];
      let minutos = 0;
      for (const parte of partes) {
        const r: any = await env.AI.run(WHISPER as any, {
          audio: base64(parte.bytes), task: 'transcribe', language: 'pt', vad_filter: true,
          initial_prompt: anterior ? anterior.slice(-200) : 'Ideia gravada em português do Brasil.',
        } as any);
        const t = String(r?.text || '').trim();
        if (t) { textos.push(t); anterior = t; }
        minutos += parte.segundos / 60;
      }
      await somarUso(env, minutos * N_WHISPER_MIN);
      transcricao = textos.join(' ').replace(/\s+/g, ' ').trim();
      await env.DB.prepare('UPDATE ideias SET transcricao = ?, atualizada_em = ? WHERE id = ?').bind(transcricao, Date.now(), id).run();
    }
    if (!transcricao) {
      await env.DB.prepare("UPDATE ideias SET status = 'pronta', titulo = 'Áudio sem fala', resumo = 'Nada foi dito nesta gravação.', texto = '', tags = '[]', erro = NULL, atualizada_em = ? WHERE id = ?").bind(Date.now(), id).run();
      return;
    }

    // Parecidas: embeddings multilíngues + cosseno.
    const emb: any = await env.AI.run(EMBED as any, { text: [transcricao.slice(0, 6000)] } as any);
    const vetor: number[] = emb?.data?.[0] || [];
    await somarUso(env, (transcricao.length / 4) * N_EMBED);
    const { results: outras } = await env.DB.prepare("SELECT id, titulo, resumo, tags, embedding FROM ideias WHERE status = 'pronta' AND id != ? AND embedding IS NOT NULL").bind(id).all<any>();
    const candidatas = outras
      .map((o) => ({ o, s: cosseno(vetor, safeArr(o.embedding) as any) }))
      .filter((x) => x.s > 0.45).sort((a, b) => b.s - a.s).slice(0, 8);

    const lista = candidatas.map((c, i) => `${i + 1}. id=${c.o.id} | ${c.o.titulo} | ${c.o.resumo} | tags: ${safeArr(c.o.tags).join(', ')}`).join('\n') || '(nenhuma)';
    const tagsExistentes = [...new Set(outras.flatMap((o) => safeArr(o.tags)))].slice(0, 80).join(', ');
    const prompt = `Você organiza o "segundo cérebro" de uma pessoa que grava ideias soltas por voz.${env.CONTEXTO_DONO ? ` Sobre ela: ${env.CONTEXTO_DONO}` : ''}

Transcrição automática da ideia (pode ter palavras erradas pelo reconhecimento de voz):
"""${transcricao.slice(0, 12000)}"""

Notas que já existem e podem ter relação:
${lista}

Tags que ele já usa: ${tagsExistentes || '(nenhuma ainda)'}

Responda só em JSON:
- titulo: até 8 palavras, claro, em português, sem aspas nem ponto final.
- resumo: 1 frase curta com a ideia central.
- texto: a ideia escrita de forma limpa, em português do Brasil, com pontuação e parágrafos; corrija só palavras claramente mal reconhecidas pelo contexto; não invente nada que ele não disse; mantenha a voz dele (primeira pessoa).
- tags: 2 a 5 tags curtas em minúsculas sem #, reaproveitando as que ele já usa quando servirem.
- ligacoes: lista de {id, motivo} só com notas da lista acima que têm relação real (mesmo assunto, continuação, contradição ou ideia que completa); motivo em até 10 palavras. Pode ser vazia.`;

    const resp: any = await env.AI.run(LLM as any, {
      messages: [{ role: 'user', content: prompt }],
      max_tokens: 1500, temperature: 0.2,
      response_format: {
        type: 'json_schema',
        json_schema: {
          type: 'object',
          properties: {
            titulo: { type: 'string' }, resumo: { type: 'string' }, texto: { type: 'string' },
            tags: { type: 'array', items: { type: 'string' } },
            ligacoes: { type: 'array', items: { type: 'object', properties: { id: { type: 'string' }, motivo: { type: 'string' } }, required: ['id', 'motivo'] } },
          },
          required: ['titulo', 'resumo', 'texto', 'tags', 'ligacoes'],
        },
      },
    } as any);
    const uIn = resp?.usage?.prompt_tokens ?? prompt.length / 3.5;
    const uOut = resp?.usage?.completion_tokens ?? 600;
    await somarUso(env, uIn * N_LLM_IN + uOut * N_LLM_OUT);
    let out: any = resp?.response;
    if (typeof out === 'string') out = JSON.parse(out.replace(/^```(json)?|```$/g, '').trim());
    const titulo = String(out?.titulo || transcricao.split(/\s+/).slice(0, 7).join(' ')).replace(/["“”.]+$/g, '').trim().slice(0, 120);
    const tags = (Array.isArray(out?.tags) ? out.tags : []).map(limparTag).filter(Boolean).slice(0, 6);
    const validos = new Set(candidatas.map((c) => c.o.id));
    const ligs = (Array.isArray(out?.ligacoes) ? out.ligacoes : []).filter((l: any) => validos.has(l?.id));

    const stmts = [
      env.DB.prepare("UPDATE ideias SET status = 'pronta', titulo = ?, resumo = ?, texto = ?, tags = ?, embedding = ?, erro = NULL, atualizada_em = ? WHERE id = ?")
        .bind(titulo, String(out?.resumo || '').slice(0, 400), String(out?.texto || transcricao), JSON.stringify(tags), JSON.stringify(vetor.map((x) => +x.toFixed(5))), Date.now(), id),
      env.DB.prepare('DELETE FROM ligacoes WHERE de = ?').bind(id),
      ...ligs.map((l: any) => env.DB.prepare('INSERT OR REPLACE INTO ligacoes (de, para, motivo) VALUES (?, ?, ?)').bind(id, l.id, String(l.motivo || '').slice(0, 120))),
    ];
    await env.DB.batch(stmts);
    await sincronizarCofre(env).catch(() => {});
  } catch (e: any) {
    const msg = String(e?.message || e).slice(0, 300);
    const st = n.tentativas + 1 >= MAX_TENTATIVAS ? 'erro' : 'fila';
    await env.DB.prepare('UPDATE ideias SET status = ?, erro = ?, atualizada_em = ? WHERE id = ?').bind(st, msg, Date.now(), id).run();
  }
}

// Corta o WAV (PCM) em pedaços de N segundos, cada um com cabeçalho próprio.
function partesWav(buf: Uint8Array, seg: number): { bytes: Uint8Array; segundos: number }[] {
  const dv = new DataView(buf.buffer, buf.byteOffset, buf.byteLength);
  const tag = (o: number) => String.fromCharCode(buf[o], buf[o + 1], buf[o + 2], buf[o + 3]);
  if (buf.length < 44 || tag(0) !== 'RIFF' || tag(8) !== 'WAVE') return [{ bytes: buf, segundos: 60 }]; // não é WAV: manda inteiro
  let off = 12, canais = 1, taxa = 16000, bits = 16, ini = 44, tam = buf.length - 44;
  while (off + 8 <= buf.length) {
    const id = tag(off), sz = dv.getUint32(off + 4, true);
    if (id === 'fmt ') { canais = dv.getUint16(off + 10, true); taxa = dv.getUint32(off + 12, true); bits = dv.getUint16(off + 22, true); }
    if (id === 'data') { ini = off + 8; tam = Math.min(sz || buf.length, buf.length - ini); break; }
    off += 8 + sz + (sz % 2);
  }
  const bps = taxa * canais * (bits / 8);
  const passo = Math.floor(bps * seg / (canais * bits / 8)) * (canais * bits / 8);
  const partes = [];
  for (let i = 0; i < tam; i += passo) {
    const pcm = buf.subarray(ini + i, ini + Math.min(i + passo, tam));
    if (pcm.length < bps * 0.3) continue;
    partes.push({ bytes: wav(pcm, taxa, canais, bits), segundos: pcm.length / bps });
  }
  return partes;
}
function wav(pcm: Uint8Array, taxa: number, canais: number, bits: number) {
  const b = new Uint8Array(44 + pcm.length), d = new DataView(b.buffer);
  const w = (o: number, s: string) => { for (let i = 0; i < 4; i++) b[o + i] = s.charCodeAt(i); };
  w(0, 'RIFF'); d.setUint32(4, 36 + pcm.length, true); w(8, 'WAVE'); w(12, 'fmt ');
  d.setUint32(16, 16, true); d.setUint16(20, 1, true); d.setUint16(22, canais, true); d.setUint32(24, taxa, true);
  d.setUint32(28, taxa * canais * bits / 8, true); d.setUint16(32, canais * bits / 8, true); d.setUint16(34, bits, true);
  w(36, 'data'); d.setUint32(40, pcm.length, true); b.set(pcm, 44);
  return b;
}
function base64(b: Uint8Array) {
  let s = '';
  for (let i = 0; i < b.length; i += 0x8000) s += String.fromCharCode(...b.subarray(i, i + 0x8000));
  return btoa(s);
}
function cosseno(a: number[], b: number[]) {
  if (!a.length || a.length !== b.length) return 0;
  let p = 0, na = 0, nb = 0;
  for (let i = 0; i < a.length; i++) { p += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i]; }
  return p / (Math.sqrt(na * nb) || 1);
}

function nomesUnicos(notas: any[]) {
  const usados = new Map<string, number>(), m = new Map<string, string>();
  for (const n of notas) {
    const base = String(n.titulo || 'Ideia').replace(/[\\/:*?"<>|#^[\]]/g, '').trim().slice(0, 80) || 'Ideia';
    const k = base.toLowerCase(), c = usados.get(k) || 0;
    usados.set(k, c + 1);
    m.set(n.id, c ? `${base} (${c + 1})` : base);
  }
  return m;
}
function markdown(n: any, lig: any[], nomes: Map<string, string>) {
  const data = new Date(n.gravada_em).toLocaleString('sv-SE', { timeZone: 'America/Sao_Paulo' }).slice(0, 16);
  const tags = safeArr(n.tags);
  const saida = lig.filter((l) => l.de === n.id && nomes.has(l.para));
  const entrada = lig.filter((l) => l.para === n.id && nomes.has(l.de));
  let md = `---\nid: ${n.id}\ncriada: ${data}\ntags: [${tags.join(', ')}]\n---\n\n# ${nomes.get(n.id)}\n\n> ${n.resumo || ''}\n\n${n.texto || n.transcricao || ''}\n`;
  if (saida.length || entrada.length) {
    md += `\n## Ligações\n`;
    for (const l of saida) md += `- [[${nomes.get(l.para)}]] — ${l.motivo || ''}\n`;
    for (const l of entrada) if (!saida.some((s) => s.para === l.de)) md += `- [[${nomes.get(l.de)}]] — ${l.motivo || ''}\n`;
  }
  md += `\n## Transcrição original\n\n${n.transcricao || ''}\n`;
  return md;
}

// Espelha as notas prontas na pasta Cérebro/ do bucket do cofre. O Obsidian puxa com o
// plugin Remotely Save. Arquivo que a pessoa editou no Obsidian (sem a marca "cerebro")
// nunca é sobrescrito nem apagado.
async function sincronizarCofre(env: Env) {
  const PASTA = 'Cérebro/';
  const { results: notas } = await env.DB.prepare("SELECT id, titulo, resumo, texto, transcricao, tags, gravada_em FROM ideias WHERE status = 'pronta' ORDER BY gravada_em").all<any>();
  const { results: lig } = await env.DB.prepare('SELECT de, para, motivo FROM ligacoes').all<any>();
  const nomes = nomesUnicos(notas);
  const desejados = new Map<string, string>();
  for (const n of notas) desejados.set(`${PASTA}${nomes.get(n.id)}.md`, markdown(n, lig, nomes));

  const existentes = new Map<string, R2Object>();
  let cursor: string | undefined;
  do {
    const l = await env.COFRE.list({ prefix: PASTA, cursor, include: ['customMetadata'] } as R2ListOptions);
    for (const o of l.objects) existentes.set(o.key, o);
    cursor = l.truncated ? l.cursor : undefined;
  } while (cursor);

  for (const [key, md] of desejados) {
    const h = await sha256(md);
    const o = existentes.get(key);
    if (o && o.customMetadata?.cerebro !== '1') continue; // editado no Obsidian: respeita
    if (o && o.customMetadata?.h === h) continue;
    await env.COFRE.put(key, md, { httpMetadata: { contentType: 'text/markdown; charset=utf-8' }, customMetadata: { cerebro: '1', h } });
  }
  for (const [key, o] of existentes) if (!desejados.has(key) && o.customMetadata?.cerebro === '1') await env.COFRE.delete(key);
}
