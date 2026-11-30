package com.backend.antigolpe;

import com.backend.antigolpe.seguranca.CabecalhosSegurancaFilter;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Cidades do IBGE por UF, prejuízo na denúncia e painel do RH. */
@SpringBootTest
class MelhoriasNovembroTest {

    static final String FONTE = "Cadastro de teste (melhorias)";

    @Autowired WebApplicationContext context;
    @Autowired CabecalhosSegurancaFilter cabecalhos;
    @Autowired JdbcTemplate jdbc;

    private MockMvc mvc;
    private String bearer;

    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(cabecalhos).build();
        String r = mvc.perform(post("/api/admin/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usuario\":\"root\",\"senha\":\"root\"}"))
            .andReturn().getResponse().getContentAsString();
        bearer = "Bearer " + JsonPath.read(r, "$.token");
    }

    @AfterEach
    void limpar() {
        String criadas = "SELECT id FROM vaga WHERE fonte_cadastrada = '" + FONTE + "'";
        jdbc.update("DELETE FROM token WHERE vaga_id IN (" + criadas + ")");
        jdbc.update("DELETE FROM vaga_curso WHERE vaga_id IN (" + criadas + ")");
        jdbc.update("DELETE FROM vaga WHERE fonte_cadastrada = '" + FONTE + "'");
    }

    private ResultActions criarVaga(String uf, String cidade) throws Exception {
        String corpo = """
            {"cargo":"Analista Teste","modalidade":"PRESENCIAL","uf":"%s","cidade":%s,"fonteCadastrada":"%s",
             "situacao":"PUBLICADA","ficticia":true,"tokenValidoAte":"%s","cursos":[]}
            """.formatted(uf, cidade == null ? "null" : "\"" + cidade + "\"", FONTE, LocalDate.now().plusDays(10));
        return mvc.perform(post("/api/admin/vagas").header("Authorization", bearer)
            .contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private ResultActions denunciar(String extra) throws Exception {
        return mvc.perform(post("/api/denuncias").contentType(MediaType.APPLICATION_JSON).content(
            "{\"urlSuspeita\":\"http://x.example\",\"descricao\":\"teste\",\"aceiteAviso\":true" + extra + "}"));
    }

    // ---------------- Cidades ----------------

    @Test
    void baseDoIbgeComTodosOsMunicipios() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cidade", Integer.class)).isEqualTo(5571);
        assertThat(jdbc.queryForObject("SELECT COUNT(DISTINCT uf) FROM cidade", Integer.class)).isEqualTo(27);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cidade WHERE capital = TRUE", Integer.class)).isEqualTo(27);
        assertThat(jdbc.queryForObject("SELECT codigo_ibge FROM cidade WHERE uf = 'SP' AND nome = 'São Paulo'", Integer.class))
            .isEqualTo(3550308);
    }

    @Test
    void cidadesPorUf() throws Exception {
        mvc.perform(get("/api/regioes/to/cidades"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(139))
            .andExpect(jsonPath("$[?(@.nome == 'Palmas')].capital").value(contains(true)))
            .andExpect(jsonPath("$[0].codigoIbge").isNumber());
        mvc.perform(get("/api/regioes/XX/cidades")).andExpect(status().isNotFound());
    }

    @Test
    void vagaAceitaSoCidadeDaUfENormalizaAGrafia() throws Exception {
        criarVaga("TO", "palmas").andExpect(status().isCreated()).andExpect(jsonPath("$.cidade").value("Palmas"));
        criarVaga("SP", "Palmas").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.mensagem").value("Cidade não encontrada nessa UF."));
        criarVaga("SP", "Cidade Inventada").andExpect(status().isBadRequest());
        criarVaga("SP", null).andExpect(status().isCreated());
    }

    @Test
    void bancoRecusaCidadeForaDaUf() {
        assertThatThrownBy(() -> jdbc.update("""
            INSERT INTO vaga (slug, cargo, modalidade, uf, cidade, fonte_cadastrada, situacao)
            VALUES ('teste-fk-cidade', 'X', 'PRESENCIAL', 'SP', 'Recife', 'x', 'RASCUNHO')
            """)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM vaga WHERE slug = 'teste-fk-cidade'", Integer.class)).isZero();
    }

    // ---------------- Prejuízo ----------------

    @Test
    void opcoesDePrejuizo() throws Exception {
        mvc.perform(get("/api/denuncias/tipos-prejuizo"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(6))
            .andExpect(jsonPath("$[0].valor").value("PAGAMENTO"))
            .andExpect(jsonPath("$[0].rotulo").value("Paguei taxa ou valor (Pix, boleto, cartão)"))
            .andExpect(jsonPath("$[5].valor").value("OUTRO"));
    }

    @Test
    void denunciaComPrejuizoEhSalvaEListadaAoRh() throws Exception {
        String r = denunciar(",\"sofreuPrejuizo\":true,\"tipoPrejuizo\":\"DOCUMENTOS\"")
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String protocolo = JsonPath.read(r, "$.protocolo");
        assertThat(jdbc.queryForMap("SELECT sofreu_prejuizo, tipo_prejuizo FROM denuncia WHERE protocolo = ?", protocolo))
            .containsEntry("SOFREU_PREJUIZO", true).containsEntry("TIPO_PREJUIZO", "DOCUMENTOS");

        mvc.perform(get("/api/admin/denuncias").header("Authorization", bearer))
            .andExpect(jsonPath("$[?(@.protocolo == '" + protocolo + "')].tipoPrejuizoRotulo")
                .value(contains("Enviei documentos pessoais")));
    }

    @Test
    void regrasDoPrejuizo() throws Exception {
        denunciar(",\"sofreuPrejuizo\":true").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.mensagem").value("Escolha como você foi lesado."));
        denunciar(",\"sofreuPrejuizo\":false,\"tipoPrejuizo\":\"OUTRO\"").andExpect(status().isBadRequest());
        denunciar(",\"sofreuPrejuizo\":true,\"tipoPrejuizo\":\"INVENTADO\"").andExpect(status().isBadRequest());
        // Sem os campos novos (chamadas antigas): continua aceito, sem prejuízo
        String r = denunciar("").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat(jdbc.queryForObject("SELECT sofreu_prejuizo FROM denuncia WHERE protocolo = ?", Boolean.class,
            (String) JsonPath.read(r, "$.protocolo"))).isFalse();
    }

    // ---------------- Painel ----------------

    @Test
    void painelExigeLoginEMostraIndicadores() throws Exception {
        mvc.perform(get("/api/admin/painel")).andExpect(status().isUnauthorized());

        criarVaga("TO", "Palmas").andExpect(status().isCreated());
        denunciar(",\"sofreuPrejuizo\":true,\"tipoPrejuizo\":\"PAGAMENTO\"").andExpect(status().isCreated());
        mvc.perform(post("/api/vagas/validar").contentType(MediaType.APPLICATION_JSON)
            .content("{\"tokenOuLink\":\"BRD-BR-SP-7K2M9Q4XH3TZ8NWD\"}")).andExpect(status().isOk());

        mvc.perform(get("/api/admin/painel").header("Authorization", bearer))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.indicadores.vagasPublicadas").value(greaterThanOrEqualTo(5)))
            .andExpect(jsonPath("$.indicadores.consultasConfirmadas30d").value(greaterThanOrEqualTo(1)))
            .andExpect(jsonPath("$.indicadores.denunciasComPrejuizo30d").value(greaterThanOrEqualTo(1)))
            .andExpect(jsonPath("$.vagasPorSituacao.length()").value(3))
            .andExpect(jsonPath("$.vagasPorModalidade[*].rotulo", contains("Presencial", "Híbrida", "Remota")))
            .andExpect(jsonPath("$.vagasPublicadasPorUf[?(@.chave == 'TO')].quantidade").value(contains(1)))
            .andExpect(jsonPath("$.consultasPorDia.length()").value(30))
            .andExpect(jsonPath("$.denunciasPorSemana.length()").value(8))
            .andExpect(jsonPath("$.prejuizoPorTipo.length()").value(6))
            .andExpect(jsonPath("$.prejuizoPorTipo[0].quantidade").value(greaterThanOrEqualTo(1)))
            .andExpect(jsonPath("$.tokensAVencer[?(@.cargo == 'Analista Teste')]").isNotEmpty())
            .andExpect(jsonPath("$.ultimasDenuncias.length()").value(lessThanOrEqualTo(5)));
    }
}
