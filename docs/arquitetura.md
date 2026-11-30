# Diagrama de arquitetura — Antigolpe

> Protótipo acadêmico, **não oficial**. Revisado em 2026-11-30 para refletir o código entregue: atores (candidato e RH),
> camadas, endpoints, banco (V1–V6), serviços externos e infraestrutura de deploy/CI.

O site (React) chama a API (Spring Boot), que consulta o PostgreSQL. A vaga é identificada **só pelo
token**, procurado pelo código no banco. O RH administra as vagas (com a cidade escolhida da lista de municípios do IBGE) e acompanha um painel numa área protegida por login (JWT). O simulador de chat (em amarelo) é uma **simulação**; com o aceite da pessoa, o print é lido pelo
**Google Gemini** através do backend (a chave nunca vai ao navegador) e, se a IA falhar, pelo OCR local. A Escola Virtual da Fundação Bradesco aparece
apenas como destino de links de cursos: não há integração.

![Arquitetura](img/arquitetura.png)

<details>
<summary>Fonte Mermaid</summary>

```mermaid
flowchart LR
  user(["Candidato<br/>(navegador)"])
  rhuser(["RH · usuário root<br/>(navegador)"])

  subgraph FE["Frontend · React 19 + Vite + Tailwind · site estático (Render)"]
    direction TB
    app["App.jsx · rotas por hash<br/>#validador · #/simulador · #/login · #/admin (protegida)<br/>tema padrão / alto contraste"]
    panel["ValidationPanel<br/>TokenValidationForm · ValidationResult"]
    neg["Somente se NÃO confirmado:<br/>ReportForm (com prejuízo) · cursos de acolhimento<br/>RegionalSuggestions"]
    pos["Se confirmado:<br/>CourseRecommendations"]
    chat["WhatsAppSimulator (simulação)<br/>extrairToken · ImageTokenReview<br/>aceite para enviar print à IA"]
    ocr["Fallback: OCR local no navegador<br/>tesseract.js · public/ocr"]
    rh["Área do RH (JWT em sessionStorage)<br/>Painel · Vagas (UF → cidade IBGE) · Denúncias"]
    api["api.js · fetch · VITE_API_URL<br/>Authorization: Bearer (só /admin)"]
    app --> panel & chat & rh
    panel --> pos & neg
    chat --> ocr
    chat --> neg
    panel & chat & neg & rh --> api
  end

  subgraph BE["API · Spring Boot 4 · Java 21 · Docker (Render)"]
    direction TB
    filt["CabecalhosSegurancaFilter<br/>cabeçalhos · corpo ≤ 32 KB (6 MB no print)"]
    lim["CORS (origens por env)<br/>LimiteRequisicoesInterceptor → 429<br/>AdminAuthInterceptor → 401"]
    ctrl["Controllers públicos<br/>vagas/validar · vagas/sugestoes · denuncias · denuncias/tipos-prejuizo<br/>regioes · regioes/{uf}/cidades · simulador/ler-imagem · actuator/health"]
    adm["Controllers do RH (JWT)<br/>admin/login · admin/painel · admin/vagas · admin/denuncias · admin/cursos"]
    svc["Services<br/>ValidacaoService · TokenExtractor · TokenService<br/>DenunciaService · SugestaoService · CursoConsulta<br/>LeituraImagemService · GeminiCliente<br/>AdminVagaService · PainelService · JwtService (HS256)"]
    obs["Metricas (Micrometer)<br/>logs com token mascarado"]
    job["RetencaoJob<br/>validações 90 d · denúncias 180 d"]
    seed["DemoSeeder<br/>(só com DEMO_SEED)"]
    filt --> lim --> ctrl & adm
    ctrl & adm --> svc
    svc -.-> obs
  end

  db[("PostgreSQL 16 (Render)<br/>Flyway V1–V6<br/>vagas · tokens · cidades IBGE<br/>validações · denúncias")]
  gem["Google Gemini API<br/>(externo · GEMINI_API_KEY)"]
  ev["Escola Virtual<br/>Fundação Bradesco<br/>(links de cursos)"]
  ci["GitHub Actions (CI)<br/>testes H2 + PostgreSQL · E2E<br/>publica só se passar"]

  user --> FE
  rhuser --> rh
  FE -- "links de cursos" --> ev
  api -- "HTTPS / JSON" --> filt
  svc -- "JPA / JDBC" --> db
  job --> db
  seed --> db
  svc -- "print (com aceite) · HTTPS" --> gem
  ci -. "deploy" .-> FE
  ci -. "deploy" .-> BE

  classDef ext fill:#ecfdf5,stroke:#059669,color:#065f46;
  classDef sim fill:#fffbeb,stroke:#b45309,color:#78350f;
  classDef ops fill:#eff6ff,stroke:#1d4ed8,color:#1e3a8a;
  class ev,gem ext;
  class chat,ocr sim;
  class ci ops;
```

</details>


## Camadas

| Camada | Tecnologia | Responsabilidade |
|---|---|---|
| Cliente | React 19, Vite, Tailwind (site estático) | Validador (campo único), resultado, denúncia e sugestões (só no não confirmado), cursos, alto contraste, simulador de chat com OCR experimental |
| Comunicação | `api.js` (fetch/JSON), `VITE_API_URL` | Erros no formato `{ mensagem }`; 0/503 nunca viram resultado negativo |
| Borda da API | `CabecalhosSegurancaFilter`, CORS, `LimiteRequisicoesInterceptor` | Cabeçalhos de segurança, corpo ≤ 32 KB, origens permitidas, 429 por cliente |
| API | Controllers → Services → Repositories (Spring Boot 4, Java 21) | Regras de validação, denúncia, sugestões, cursos; DTOs separados das entidades |
| Dados | PostgreSQL 16 + Flyway (V1–V6); H2 só em testes/demonstração | Ver [MER](mer.md) e [DER](der.md); V5 carrega os municípios do IBGE, V6 o prejuízo na denúncia |
| Área do RH | `#/login`, `#/admin`; `AdminAuthInterceptor` + `JwtService` | Painel (indicadores e gráficos), gestão de vagas e leitura de denúncias, só com JWT válido |
| Serviços externos | Google Gemini (leitura de print, com aceite); links para a Escola Virtual | Nenhuma integração oficial com Bradesco, WhatsApp ou sistemas de vagas |
| CI | GitHub Actions (`.github/workflows/ci.yml`) | Testes (H2 + PostgreSQL), lint, build, E2E; o Render só publica com o CI verde |
| Operação | Actuator (`/actuator/health`), Micrometer, `RetencaoJob` | Health check, métricas sem dados sensíveis, retenção 90/180 dias |
| Deploy (preparado) | `render.yaml`, `backend/Dockerfile` | API Docker, site estático, PostgreSQL gerenciado — ver [DEPLOY](DEPLOY.md) |

## Endpoints

| Método | Rota | Uso |
|---|---|---|
| POST | `/api/vagas/validar` | Validação de token, link ou texto (link nunca acessado) |
| POST | `/api/denuncias` | Denúncia opcional (protocolo `AG-…`), não enviada a terceiros |
| GET | `/api/vagas/sugestoes?uf=` | Até 3 vagas publicadas (UF escolhida → remotas) |
| GET | `/api/regioes` | 27 UFs para escolha manual |
| GET | `/api/regioes/{uf}/cidades` | Municípios do IBGE da UF |
| GET | `/api/denuncias/tipos-prejuizo` | Opções de "Como você foi lesado?" |
| POST | `/api/simulador/ler-imagem` | Leitura do token de um print pelo Gemini (com aceite) |
| GET | `/api/admin/painel` | Indicadores e séries do painel do RH — requer JWT |
| POST | `/api/admin/login` | Login do RH (`root`/`root`) → JWT de 8 h |
| GET/POST | `/api/admin/vagas` | Listar / criar vaga (gera token) — requer JWT |
| GET/PUT/DELETE | `/api/admin/vagas/{id}` | Ver / editar / excluir vaga — requer JWT |
| POST | `/api/admin/vagas/{id}/encerrar` | Encerrar vaga — requer JWT |
| GET | `/api/admin/denuncias`, `/api/admin/cursos` | Denúncias (leitura) e catálogo de cursos — requer JWT |
| GET | `/actuator/health` | Health check |

Contrato completo: [`contracts/api.yaml`](../contracts/api.yaml).

## Fluxo de uma validação

1. A pessoa cola o token, o link ou a mensagem (ou, no simulador, anexa um print lido por OCR no navegador e revisa o token).
2. `POST /api/vagas/validar` → `TokenExtractor` localiza o candidato (`BRD-…`) só por texto.
3. O banco é consultado pelo código do token (texto, D056). Confirma somente se o token estiver ativo, vigente, a vaga publicada e o prefixo regional coincidir.
4. A validação é registrada sem o token (`validacao`), e as métricas são incrementadas.
5. **Confirmado:** cargo, região e cursos da vaga, com aviso de que isso não garante a autenticidade da mensagem.
6. **Não confirmado:** a mesma resposta para não encontrado, expirado, revogado e vaga encerrada (anti-enumeração), nunca "golpe"; o site mostra orientação, denúncia opcional, cursos de segurança e sugestões regionais.
