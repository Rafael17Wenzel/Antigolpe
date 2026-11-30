package com.backend.antigolpe.denuncias;

import com.backend.antigolpe.dto.DenunciaRequest;
import com.backend.antigolpe.dto.DenunciaResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;

/**
 * Registro de denúncias. Não há rota pública de consulta ou listagem: o acesso
 * aos registros é restrito (ver docs/SECURITY.md e DECISIONS D032).
 */
@RestController
@RequestMapping("/api/denuncias")
public class DenunciaController {

    private final DenunciaService service;

    public DenunciaController(DenunciaService service) {
        this.service = service;
    }

    public record OpcaoPrejuizo(String valor, String rotulo) {}

    /** Opções de "Como você foi lesado?" (fonte única para o site). */
    @GetMapping("/tipos-prejuizo")
    public List<OpcaoPrejuizo> tiposPrejuizo() {
        return Arrays.stream(TipoPrejuizo.values()).map(t -> new OpcaoPrejuizo(t.name(), t.rotulo())).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DenunciaResponse registrar(@Valid @RequestBody DenunciaRequest request) {
        return service.registrar(request);
    }
}
