# MozArt — Institucional

Site institucional da MozArt. Design • Publicidade • Estratégia.
Domínio pretendido: https://mozarts.com.br.

## Desenvolvimento
Node.js 22 recomendado.
```bash
npm install
npm run dev
npm run build
npm run preview
```

## Publicação
Netlify: comando `npm run build`, diretório `dist`. Ative a detecção de formulários no painel e publique novamente antes de testar o formulário de orçamento. Configure o domínio e HTTPS no painel da hospedagem. Não há backend próprio nem segredos no frontend.

## M02 — artes premium
A mídia é carregada somente quando `public/brand/media/manifest.json` contém `{"ready":true}`. Extraia o pacote M02 fornecido ao proprietário na raiz do repositório, confira os arquivos e faça commit de `public/brand/media/`. O modo sem pacote mantém as artes provisórias e não dispara requisições para imagens ausentes. O formulário não envia no servidor de desenvolvimento Vite.

## Evolução do produto
Consulte `docs/PRODUCT-ROADMAP.md`. Não existe login ou painel administrativo funcional nesta versão; não publique segredos nem dados comerciais neste repositório público.

## Pendências de homologação
- Substituir o emblema vetorial provisório e os mockups CSS pelos arquivos oficiais da identidade e fotografias aprovadas.
- Validar os três projetos ilustrativos do layout (MISE, One World Software, EVERSA) e suas autorizações antes de publicar portfólio como cases reais.
- Confirmar número WhatsApp, redes sociais e vídeo institucional antes de habilitar links.
- Configurar recebimento, tratamento e retenção dos dados do formulário; revisar aviso de privacidade.
- Executar build e testes em navegador antes de publicar.

O repositório é público: não adicionar manuais confidenciais, credenciais ou dados de clientes.
