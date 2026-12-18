# Cérebro

Gravador de ideias por voz para Android + segundo cérebro na Cloudflare.
Você grava uma ideia solta em um toque; depois ela é transcrita, ganha título,
resumo e tags, e é ligada às ideias parecidas. As notas aparecem numa página web
e no seu cofre do Obsidian.

## Como funciona

- **`android/`**: app Cérebro. Abrir o app já grava. Também grava pelo widget,
  pelo bloco das Configurações rápidas e pelo atalho do ícone. Sem internet, a
  ideia espera no celular e sobe depois.
- **`worker/`**: um Cloudflare Worker.
  - R2 guarda os áudios; Workers AI transcreve (Whisper large v3 turbo, em português),
    organiza (Llama 3.3 70B) e liga notas parecidas (bge-m3); D1 guarda tudo.
  - Página do segundo cérebro em `/`, com busca, tags, mapa de ligações e edição.
  - Cofre do Obsidian: cada nota vira um `.md` com `[[ligações]]` num bucket R2,
    que o plugin **Remotely Save** do Obsidian sincroniza (celular e PC).
    Também dá para baixar tudo em `/api/export.zip`.
- **Custo:** cabe no plano Workers Paid. O worker limita a IA a
  `LIMITE_DIARIO_NEURONIOS` por dia (padrão 6.000; a conta tem 10.000 grátis/dia).

## Instalar

1. **Cloudflare** (com `npx wrangler login`):
   ```bash
   cd worker && npm install
   npx wrangler d1 create cerebro-db          # copie o database_id para wrangler.jsonc
   npx wrangler r2 bucket create cerebro-audios
   npx wrangler r2 bucket create cerebro-cofre
   npx wrangler d1 execute cerebro-db --remote --file schema.sql
   npx wrangler deploy
   ```
   Opcional: em `vars`, `CONTEXTO_DONO` com uma frase sobre você, para a IA ligar melhor as ideias.
2. **App:** baixe o APK em *Releases* (ou compile com `./gradlew assembleRelease` em `android/`).
   Abra o endereço do seu worker no celular e toque em **Conectar o app**,
   ou cole o endereço quando o app pedir.
3. **Obsidian:** instale o plugin Remotely Save, escolha S3-compatible e use
   o endpoint `https://<ID-DA-CONTA>.r2.cloudflarestorage.com`, região `auto`,
   bucket `cerebro-cofre` e uma chave de API do R2 só de leitura e escrita nesse bucket.

## Segurança

- O app cria a própria chave no celular e a registra uma vez em `/api/parear`;
  depois o servidor fecha o pareamento. Para parear outro aparelho:
  `npx wrangler d1 execute cerebro-db --remote --command "UPDATE config SET valor='1' WHERE chave='parear'"`.
- Nenhuma chave fica no código. Para APKs assinados sempre com a mesma chave,
  configure os segredos `KEYSTORE_B64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` e `KEY_PASSWORD` no GitHub.

## Licença

MIT
