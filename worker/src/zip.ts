// ZIP sem compressão (método "store"), nomes em UTF-8. Suficiente para um cofre de .md.
const TAB = (() => {
  const t = new Uint32Array(256);
  for (let n = 0; n < 256; n++) { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; t[n] = c >>> 0; }
  return t;
})();
function crc32(d: Uint8Array) {
  let c = 0xffffffff;
  for (let i = 0; i < d.length; i++) c = TAB[(c ^ d[i]) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}

export function zipStore(arquivos: { nome: string; dados: Uint8Array }[]): Uint8Array {
  const enc = new TextEncoder();
  const locais: Uint8Array[] = [], centrais: Uint8Array[] = [];
  let off = 0;
  for (const a of arquivos) {
    const nome = enc.encode(a.nome), crc = crc32(a.dados), n = a.dados.length;
    const l = new Uint8Array(30 + nome.length), dl = new DataView(l.buffer);
    dl.setUint32(0, 0x04034b50, true); dl.setUint16(4, 20, true); dl.setUint16(6, 0x0800, true);
    dl.setUint32(14, crc, true); dl.setUint32(18, n, true); dl.setUint32(22, n, true); dl.setUint16(26, nome.length, true);
    l.set(nome, 30);
    const c = new Uint8Array(46 + nome.length), dc = new DataView(c.buffer);
    dc.setUint32(0, 0x02014b50, true); dc.setUint16(4, 20, true); dc.setUint16(6, 20, true); dc.setUint16(8, 0x0800, true);
    dc.setUint32(16, crc, true); dc.setUint32(20, n, true); dc.setUint32(24, n, true); dc.setUint16(28, nome.length, true);
    dc.setUint32(42, off, true); c.set(nome, 46);
    locais.push(l, a.dados); centrais.push(c);
    off += l.length + n;
  }
  const tamCentral = centrais.reduce((s, c) => s + c.length, 0);
  const fim = new Uint8Array(22), df = new DataView(fim.buffer);
  df.setUint32(0, 0x06054b50, true); df.setUint16(8, arquivos.length, true); df.setUint16(10, arquivos.length, true);
  df.setUint32(12, tamCentral, true); df.setUint32(16, off, true);
  const tudo = new Uint8Array(off + tamCentral + 22);
  let p = 0;
  for (const x of [...locais, ...centrais, fim]) { tudo.set(x, p); p += x.length; }
  return tudo;
}
