package com.backend.antigolpe.regioes;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

/** UFs e municípios (IBGE) para seleção manual de região (dados públicos de referência). */
@RestController
public class RegiaoController {

    public record Regiao(String uf, String nome) {}

    public record Cidade(int codigoIbge, String nome, boolean capital) {}

    private final JdbcTemplate jdbc;

    public RegiaoController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/regioes")
    public List<Regiao> listar() {
        return jdbc.query("SELECT uf, nome FROM regiao ORDER BY nome",
            (rs, i) -> new Regiao(rs.getString("uf"), rs.getString("nome")));
    }

    /** Municípios da UF, em ordem alfabética (dados do IBGE carregados pela migration V5). */
    @GetMapping("/api/regioes/{uf}/cidades")
    public List<Cidade> cidades(@PathVariable String uf) {
        String sigla = uf.trim().toUpperCase(Locale.ROOT);
        Integer existe = jdbc.queryForObject("SELECT COUNT(*) FROM regiao WHERE uf = ?", Integer.class, sigla);
        if (existe == null || existe == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "UF não encontrada.");
        }
        return jdbc.query("SELECT codigo_ibge, nome, capital FROM cidade WHERE uf = ? ORDER BY nome",
            (rs, i) -> new Cidade(rs.getInt("codigo_ibge"), rs.getString("nome"), rs.getBoolean("capital")), sigla);
    }
}
