const API_URL = (
  import.meta.env.VITE_API_URL || "http://localhost:8080"
).replace(/\/+$/, "");

async function request(endpoint, { method = "GET", data, token } = {}) {
  let response;

  try {
    response = await fetch(`${API_URL}${endpoint}`, {
      method,
      headers: {
        ...(data !== undefined && { "Content-Type": "application/json" }),
        Accept: "application/json",
        ...(token && { Authorization: `Bearer ${token}` })
      },
      body: data !== undefined ? JSON.stringify(data) : undefined
    });
  } catch {
    const error = new Error(
      "Não foi possível conectar ao serviço agora. Isso não indica golpe; tente novamente em instantes."
    );
    error.status = 0;
    throw error;
  }

  const text = await response.text();
  let result = {};

  if (text) {
    try {
      result = JSON.parse(text);
    } catch {
      result = { mensagem: text };
    }
  }

  if (!response.ok) {
    const message =
      result.mensagem ||
      result.detail ||
      result.message ||
      `Erro na requisição (HTTP ${response.status}).`;

    const error = new Error(message);
    error.status = response.status;
    throw error;
  }

  return result;
}

/**
 * POST /api/vagas/validar
 *
 * Requisição: { tokenOuLink: string }  (a vaga é identificada pelo token no backend)
 * Resposta: { status: "CONFIRMADO" | "NAO_CONFIRMADO", mensagem, vaga | null,
 *             idValidacao, cursosRecomendados }
 * 503: consulta indisponível (não é resultado negativo).
 */
export function validarVaga(tokenOuLink) {
  return request("/api/vagas/validar", {
    method: "POST",
    data: { tokenOuLink }
  });
}

/**
 * POST /api/denuncias
 *
 * DenunciaRequest:
 * {
 *   urlSuspeita: string,
 *   emailContato?: string,
 *   descricao: string,
 *   idValidacao?: string,  // referência opcional à consulta
 *   aceiteAviso: boolean   // leitura do aviso de privacidade (obrigatória)
 * }
 *
 * 201: { recebida, protocolo, mensagem }. 503: não registrada (nunca mostrar como sucesso).
 */
export function registrarDenuncia({
  urlSuspeita,
  emailContato,
  descricao,
  idValidacao,
  aceiteAviso,
  sofreuPrejuizo,
  tipoPrejuizo
}) {
  return request("/api/denuncias", {
    method: "POST",
    data: {
      urlSuspeita,
      emailContato: emailContato || null,
      descricao,
      idValidacao: idValidacao || null,
      aceiteAviso: Boolean(aceiteAviso),
      sofreuPrejuizo: Boolean(sofreuPrejuizo),
      tipoPrejuizo: sofreuPrejuizo ? tipoPrejuizo || null : null
    }
  });
}

/**
 * GET /api/regioes → [{ uf, nome }]  (seleção manual de região; sem geolocalização)
 */
export function listarRegioes() {
  return request("/api/regioes");
}

/**
 * GET /api/vagas/sugestoes?uf=XX
 * Até 3 vagas publicadas e com fonte cadastrada; sem UF, somente remotas.
 * Resposta: { uf, criterio, vagas: [{ id, cargo, modalidade, uf, cidade, fonteCadastrada, ficticia }], aviso }
 */
export function sugerirVagas(uf) {
  const query = uf ? `?uf=${encodeURIComponent(uf)}` : "";
  return request(`/api/vagas/sugestoes${query}`);
}

// ---------------------------------------------------------------------------------------------
// Área do RH (rotas protegidas por JWT). Erros 401 trazem error.status === 401.
// ---------------------------------------------------------------------------------------------

/** POST /api/admin/login → { token, expiraEm, usuario } */
export function entrarComoRh(usuario, senha) {
  return request("/api/admin/login", { method: "POST", data: { usuario, senha } });
}

export function listarVagasRh(token) {
  return request("/api/admin/vagas", { token });
}

/** VagaForm: { cargo, modalidade, uf, cidade, fonteCadastrada, situacao, ficticia, tokenValidoAte, cursos } */
export function criarVagaRh(token, form) {
  return request("/api/admin/vagas", { method: "POST", data: form, token });
}

export function atualizarVagaRh(token, id, form) {
  return request(`/api/admin/vagas/${encodeURIComponent(id)}`, { method: "PUT", data: form, token });
}

export function encerrarVagaRh(token, id) {
  return request(`/api/admin/vagas/${encodeURIComponent(id)}/encerrar`, { method: "POST", token });
}

export function excluirVagaRh(token, id) {
  return request(`/api/admin/vagas/${encodeURIComponent(id)}`, { method: "DELETE", token });
}

export function listarCursosRh(token) {
  return request("/api/admin/cursos", { token });
}

export function listarDenunciasRh(token) {
  return request("/api/admin/denuncias", { token });
}

/**
 * POST /api/simulador/ler-imagem (multipart): leitura do token de um print pelo Google Gemini.
 * Só chamar com consentimento explícito da pessoa. Resposta: { token | null, origem: "ia" }.
 * 503 (serviço com problemas), 429 (limite) ou falha de rede: usar a leitura local.
 */
export async function lerImagemComIa(arquivo) {
  const dados = new FormData();
  dados.append("imagem", arquivo);
  dados.append("consentimento", "true");
  let response;
  try {
    response = await fetch(`${API_URL}/api/simulador/ler-imagem`, {
      method: "POST",
      body: dados,
      headers: { Accept: "application/json" }
    });
  } catch {
    const error = new Error("Serviço de leitura por IA indisponível.");
    error.status = 0;
    throw error;
  }
  let corpo;
  try {
    corpo = await response.json();
  } catch {
    corpo = {};
  }
  if (!response.ok) {
    const error = new Error(corpo.mensagem || `Erro na leitura por IA (HTTP ${response.status}).`);
    error.status = response.status;
    throw error;
  }
  return corpo;
}

/** GET /api/regioes/{uf}/cidades → [{ codigoIbge, nome, capital }] (municípios do IBGE) */
export function listarCidades(uf) {
  return request(`/api/regioes/${encodeURIComponent(uf)}/cidades`);
}

/** GET /api/denuncias/tipos-prejuizo → [{ valor, rotulo }] */
export function listarTiposPrejuizo() {
  return request("/api/denuncias/tipos-prejuizo");
}

/** GET /api/admin/painel → indicadores, séries e listas do painel do RH (requer JWT) */
export function painelRh(token) {
  return request("/api/admin/painel", { token });
}
