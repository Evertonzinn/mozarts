# MozArt — evolução do institucional para plataforma comercial

## Decisão arquitetural proposta
O site público mantém sua implantação estática. A futura plataforma utiliza React/TypeScript, Java 21/Spring Boot e PostgreSQL; um monólito modular, com frontend e API em mesma origem via Caddy ou proxy equivalente. Separar portal cliente, área operacional e administração master na autorização do servidor. Não é necessário microsserviço, Redis ou fila nesta fase.

O repositório atual é público. Antes de versionar código interno do master e documentação operacional, revisar a visibilidade com o proprietário. Nunca versionar credenciais, dados de clientes, propostas reais ou chaves. Não alterar outros repositórios.

## Sequência e critérios de aceite
| Missão | Entrega | Aceite mínimo |
|---|---|---|
| M02 | Visual premium | mídia, responsividade, acessibilidade, homologação |
| M03 | Base da API e persistência | migrations versionadas, PostgreSQL, health, testes e deploy local |
| M04 | Identidade e segurança | login, convite, recuperação, sessões revogáveis, rate limiting e testes de isolamento |
| M05 | Master operacional | clientes, usuários, papéis, permissões, auditoria |
| M06 | CRM e captação | leads, clientes, histórico e conversão de oportunidades |
| M07 | Gerador de propostas | rascunho, itens, preços em centavos, descontos, validade, versões imutáveis, PDF e revisão |
| M08 | Portal cliente | somente dados autorizados, propostas e acompanhamento de projetos |
| M09 | Homologação | backup/restore, observabilidade, segurança, testes ponta a ponta |

## Modelo lógico a validar
- organization: cadastro de empresa cliente; a agência é operadora do sistema.
- account, organization_membership: identidades, vínculo e papéis; autorização contextual.
- lead, opportunity, customer: captação e relacionamento.
- proposal, proposal_version, proposal_item: preço e condições congelados por versão enviada.
- proposal_event: registro de criação, envio, visualização, aceite ou recusa.
- audit_event: operação, autor, entidade, momento; sem segredos.

Papéis candidatos: MASTER_ADMIN, AGENCY_STAFF, CLIENT_ADMIN, CLIENT_MEMBER. O master exige menor privilégio, MFA e trilha de auditoria; nenhum papel é concedido pelo frontend. Isolar clientes por organização na API, consultas e testes. Não criar uma estrutura multi-agência SaaS sem necessidade comercial comprovada.

## Regras da proposta
Valores monetários em centavos ou decimal exato. Totais recalculados no servidor; regras de arredondamento explícitas. Estados: DRAFT, SENT, ACCEPTED, REJECTED, EXPIRED, CANCELLED. Versionamento de condições e itens; alterações após envio geram revisão, não reescrita do histórico. Aceite com transação, controle de concorrência e idempotência. Links externos, se aprovados, devem expirar e usar tokens aleatórios armazenados como hash. PDF com layout MozArt. Não declarar aceite como assinatura digital qualificada.

## Segurança, operação e privacidade
Autenticação e autorização server-side, cookies seguros HttpOnly quando aplicável, CSRF, limitação de tentativas, senhas com hash forte, validação de entrada, auditoria e isolamento. PostgreSQL com constraints, transações, migrations e restauração testada. Revisar LGPD, finalidade, retenção, consentimento quando pertinente e acesso aos dados. Observabilidade sem PII em logs. Nenhum painel fictício ou endpoint não protegido deve ser publicado.

## Status
Somente M01 e integração visual M02 estão versionadas. Os módulos privados são planejamento; não há banco, API, login, master ou gerador de propostas operacional nesta versão.
