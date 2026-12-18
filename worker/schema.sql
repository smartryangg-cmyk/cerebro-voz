-- Segundo cérebro: ideias gravadas por voz, transcritas e ligadas.
CREATE TABLE IF NOT EXISTS tokens (hash TEXT PRIMARY KEY, nome TEXT, criado_em INTEGER);
CREATE TABLE IF NOT EXISTS ideias (
  id TEXT PRIMARY KEY,
  gravada_em INTEGER NOT NULL,
  recebida_em INTEGER NOT NULL,
  duracao_ms INTEGER DEFAULT 0,
  audio_key TEXT,
  status TEXT NOT NULL DEFAULT 'fila',      -- fila | transcrevendo | pronta | erro
  tentativas INTEGER NOT NULL DEFAULT 0,
  erro TEXT,
  transcricao TEXT,
  titulo TEXT,
  resumo TEXT,
  texto TEXT,
  tags TEXT,                                -- JSON array
  embedding TEXT,                           -- JSON array (bge-m3)
  atualizada_em INTEGER
);
CREATE INDEX IF NOT EXISTS ideias_status ON ideias(status, gravada_em);
CREATE TABLE IF NOT EXISTS ligacoes (de TEXT NOT NULL, para TEXT NOT NULL, motivo TEXT, PRIMARY KEY (de, para));
CREATE TABLE IF NOT EXISTS uso_ia (dia TEXT PRIMARY KEY, neuronios REAL NOT NULL DEFAULT 0);
CREATE TABLE IF NOT EXISTS config (chave TEXT PRIMARY KEY, valor TEXT);
-- Abre o pareamento para o primeiro aparelho (o app fecha ao parear).
INSERT OR IGNORE INTO config (chave, valor) VALUES ('parear', '1');
