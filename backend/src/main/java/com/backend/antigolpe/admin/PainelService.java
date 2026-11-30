package com.backend.antigolpe.admin;

import com.backend.antigolpe.denuncias.TipoPrejuizo;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

/**
 * Indicadores do painel do RH (D066). Só contagens e listas curtas, calculadas a cada pedido;
 * datas agrupadas no horário de Brasília. Nenhum token completo de validação ou dado de quem consultou.
 */
@Service
public class PainelService {

    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    static final int DIAS_CONSULTAS = 30;
    static final int SEMANAS_DENUNCIAS = 8;
    static final int DIAS_TOKEN_A_VENCER = 30;

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    public PainelService(NamedParameterJdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public record Contagem(String chave, String rotulo, long quantidade) {}
    public record ConsultasDia(LocalDate data, long confirmadas, long naoConfirmadas) {}
    public record DenunciasSemana(LocalDate inicio, long total, long comPrejuizo) {}
    public record TokenAVencer(String vagaId, String cargo, String codigo, OffsetDateTime validoAte) {}
    public record UltimaDenuncia(String protocolo, OffsetDateTime registradaEm, String tipoPrejuizoRotulo) {}

    public record Indicadores(long vagasPublicadas, long vagasTotal, long tokensAtivos, long tokensAVencer,
                              long consultas30d, long consultasConfirmadas30d, long denuncias30d,
                              long denunciasComPrejuizo30d) {}

    public record Painel(OffsetDateTime geradoEm, Indicadores indicadores, List<Contagem> vagasPorSituacao,
                         List<Contagem> vagasPorModalidade, List<Contagem> vagasPublicadasPorUf,
                         List<ConsultasDia> consultasPorDia, List<DenunciasSemana> denunciasPorSemana,
                         List<Contagem> prejuizoPorTipo, List<TokenAVencer> tokensAVencer,
                         List<UltimaDenuncia> ultimasDenuncias) {}

    @Transactional(readOnly = true)
    public Painel montar() {
        OffsetDateTime agora = OffsetDateTime.now(clock);
        LocalDate hoje = agora.atZoneSameInstant(FUSO).toLocalDate();

        // Vagas
        Map<String, Long> porSituacao = contar("SELECT situacao AS k, COUNT(*) AS n FROM vaga GROUP BY situacao", Map.of());
        Map<String, Long> porModalidade = contar("SELECT modalidade AS k, COUNT(*) AS n FROM vaga GROUP BY modalidade", Map.of());
        List<Contagem> porUf = jdbc.query("""
            SELECT COALESCE(v.uf, 'RM') AS k, COUNT(*) AS n FROM vaga v
             WHERE v.situacao = 'PUBLICADA' GROUP BY COALESCE(v.uf, 'RM') ORDER BY n DESC, k
            """, Map.of(), (rs, i) -> new Contagem(rs.getString("k").trim(),
                "RM".equals(rs.getString("k").trim()) ? "Remota" : rs.getString("k").trim(), rs.getLong("n")));

        // Tokens
        Map<String, Object> pAgora = Map.of("agora", agora, "limite", agora.plusDays(DIAS_TOKEN_A_VENCER));
        Long tokensAtivos = jdbc.queryForObject("""
            SELECT COUNT(*) FROM token WHERE ativo = TRUE AND valido_de <= :agora AND valido_ate > :agora
            """, pAgora, Long.class);
        List<TokenAVencer> aVencer = jdbc.query("""
            SELECT v.slug, v.cargo, t.codigo, t.valido_ate FROM token t JOIN vaga v ON v.id = t.vaga_id
             WHERE t.ativo = TRUE AND v.situacao = 'PUBLICADA' AND t.valido_de <= :agora
               AND t.valido_ate > :agora AND t.valido_ate <= :limite
             ORDER BY t.valido_ate
            """, pAgora, (rs, i) -> new TokenAVencer(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getObject(4, OffsetDateTime.class)));

        // Consultas (validações) dos últimos 30 dias, por dia
        LocalDate inicioConsultas = hoje.minusDays(DIAS_CONSULTAS - 1L);
        Map<LocalDate, long[]> porDia = new TreeMap<>();
        for (int i = 0; i < DIAS_CONSULTAS; i++) porDia.put(inicioConsultas.plusDays(i), new long[2]);
        jdbc.query("SELECT criada_em, status_publico FROM validacao WHERE criada_em >= :desde",
            Map.of("desde", inicioConsultas.atStartOfDay(FUSO).toOffsetDateTime()), rs -> {
                LocalDate dia = rs.getObject(1, OffsetDateTime.class).atZoneSameInstant(FUSO).toLocalDate();
                long[] c = porDia.get(dia);
                if (c != null) c["CONFIRMADO".equals(rs.getString(2)) ? 0 : 1]++;
            });
        List<ConsultasDia> consultas = porDia.entrySet().stream()
            .map(e -> new ConsultasDia(e.getKey(), e.getValue()[0], e.getValue()[1])).toList();
        long consultasTotal = consultas.stream().mapToLong(c -> c.confirmadas() + c.naoConfirmadas()).sum();
        long consultasConfirmadas = consultas.stream().mapToLong(ConsultasDia::confirmadas).sum();

        // Denúncias: por semana (segunda a domingo) e por tipo de prejuízo
        LocalDate semanaAtual = hoje.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate inicioSemanas = semanaAtual.minusWeeks(SEMANAS_DENUNCIAS - 1L);
        Map<LocalDate, long[]> porSemana = new TreeMap<>();
        for (int i = 0; i < SEMANAS_DENUNCIAS; i++) porSemana.put(inicioSemanas.plusWeeks(i), new long[2]);
        jdbc.query("SELECT registrada_em, sofreu_prejuizo FROM denuncia WHERE registrada_em >= :desde",
            Map.of("desde", inicioSemanas.atStartOfDay(FUSO).toOffsetDateTime()), rs -> {
                LocalDate semana = rs.getObject(1, OffsetDateTime.class).atZoneSameInstant(FUSO).toLocalDate()
                    .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                long[] c = porSemana.get(semana);
                if (c != null) {
                    c[0]++;
                    if (rs.getBoolean(2)) c[1]++;
                }
            });
        List<DenunciasSemana> semanas = porSemana.entrySet().stream()
            .map(e -> new DenunciasSemana(e.getKey(), e.getValue()[0], e.getValue()[1])).toList();

        Map<String, Object> p30 = Map.of("desde", inicioConsultas.atStartOfDay(FUSO).toOffsetDateTime());
        Long denuncias30 = jdbc.queryForObject("SELECT COUNT(*) FROM denuncia WHERE registrada_em >= :desde", p30, Long.class);
        Long prejuizo30 = jdbc.queryForObject(
            "SELECT COUNT(*) FROM denuncia WHERE registrada_em >= :desde AND sofreu_prejuizo = TRUE", p30, Long.class);

        Map<String, Long> tipos = contar("""
            SELECT tipo_prejuizo AS k, COUNT(*) AS n FROM denuncia WHERE tipo_prejuizo IS NOT NULL GROUP BY tipo_prejuizo
            """, Map.of());
        List<Contagem> prejuizoPorTipo = Arrays.stream(TipoPrejuizo.values())
            .map(t -> new Contagem(t.name(), t.rotulo(), tipos.getOrDefault(t.name(), 0L)))
            .sorted(Comparator.comparingLong(Contagem::quantidade).reversed())
            .toList();

        List<UltimaDenuncia> ultimas = jdbc.query("""
            SELECT protocolo, registrada_em, tipo_prejuizo FROM denuncia ORDER BY registrada_em DESC, id DESC LIMIT 5
            """, Map.of(), (rs, i) -> new UltimaDenuncia(rs.getString(1), rs.getObject(2, OffsetDateTime.class),
                rs.getString(3) == null ? null : TipoPrejuizo.valueOf(rs.getString(3)).rotulo()));

        long vagasTotal = porSituacao.values().stream().mapToLong(Long::longValue).sum();
        Indicadores ind = new Indicadores(porSituacao.getOrDefault("PUBLICADA", 0L), vagasTotal,
            tokensAtivos == null ? 0 : tokensAtivos, aVencer.size(), consultasTotal, consultasConfirmadas,
            denuncias30 == null ? 0 : denuncias30, prejuizo30 == null ? 0 : prejuizo30);

        return new Painel(agora, ind,
            fixas(porSituacao, List.of("PUBLICADA", "RASCUNHO", "ENCERRADA"), List.of("Publicadas", "Rascunho", "Encerradas")),
            fixas(porModalidade, List.of("PRESENCIAL", "HIBRIDA", "REMOTA"), List.of("Presencial", "Híbrida", "Remota")),
            porUf, consultas, semanas, prejuizoPorTipo, aVencer, ultimas);
    }

    private Map<String, Long> contar(String sql, Map<String, Object> params) {
        Map<String, Long> m = new HashMap<>();
        jdbc.query(sql, params, rs -> {
            m.put(rs.getString("k").trim(), rs.getLong("n"));
        });
        return m;
    }

    private static List<Contagem> fixas(Map<String, Long> m, List<String> chaves, List<String> rotulos) {
        List<Contagem> lista = new ArrayList<>();
        for (int i = 0; i < chaves.size(); i++) {
            lista.add(new Contagem(chaves.get(i), rotulos.get(i), m.getOrDefault(chaves.get(i), 0L)));
        }
        return lista;
    }
}
