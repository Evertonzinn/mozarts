# M13 — Analytics e SEO

GA4: G-8KFGNFZF83. Somente HTTPS em mozarts.com.br e www.mozarts.com.br, e somente após consentimento expresso. Desenvolvimento e preview em outros hosts não enviam métricas. A preferência pode ser alterada no rodapé. Não cadastrar eventos com nome, e-mail ou mensagem de orçamento.

## Antes da publicação
- No GA4, desativar Interações com formulários e coleta de dados fornecidos pelo usuário. Verificar também Google Signals e personalização de anúncios. A configuração da propriedade é independente do código.
- Testar em janela privada: antes da escolha e após recusar, nenhuma requisição ao Google Analytics/Tag Manager. Aceitar: verificar gtag/js e collect no navegador e GA4 Tempo real. Revogar: verificar ausência de novos eventos e cookies GA. O carregamento de fontes externas é independente da tag.
- Revisar política de privacidade completa, identificação do controlador, retenção e direitos do titular antes do lançamento. O banner não equivale a certificação LGPD.
- O envio do briefing continua desativado por padrão, sem eventos de conversão fictícios.
- Rodar npm install --package-lock-only --ignore-scripts, revisar e versionar package-lock.json se ainda ausente; npm ci && npm run build.

## Search Console
1. Criar propriedade Domínio mozarts.com.br em https://search.google.com/search-console.
2. Copiar TXT google-site-verification fornecido pelo Google e criar registro TXT @ na zona exclusiva mozarts.com.br da Cloudflare. Não modificar NS, CNAME ou outros domínios.
3. Verificar a propriedade quando o TXT estiver público.
4. Enviar https://mozarts.com.br/sitemap.xml, inspecionar https://mozarts.com.br/ e solicitar indexação.
5. Conferir canonical e acesso HTTP 200. O sitemap já existente contém somente a URL canônica, sem fragmentos.
6. Vincular Search Console à propriedade GA4 quando ambos estiverem verificados.
