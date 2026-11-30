package com.backend.antigolpe.dto;

import com.backend.antigolpe.denuncias.TipoPrejuizo;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * @param urlSuspeita  link, token ou texto denunciado (obrigatório)
 * @param emailContato contato opcional
 * @param descricao    detalhes (obrigatório)
 * @param idValidacao  referência opcional à consulta que originou a denúncia
 * @param aceiteAviso  confirmação de leitura do aviso de privacidade (obrigatória)
 * @param sofreuPrejuizo se a pessoa sofreu algum prejuízo (opcional; ausente = não)
 * @param tipoPrejuizo   como foi lesada; obrigatório quando sofreuPrejuizo = true
 */
public record DenunciaRequest(
    @NotBlank(message = "Informe o link, token ou texto suspeito.")
    @Size(max = 2048, message = "O link informado é longo demais (máximo de 2048 caracteres).")
    String urlSuspeita,

    @Email(message = "Informe um e-mail válido ou deixe o campo em branco.")
    @Size(max = 254, message = "O e-mail informado é longo demais.")
    String emailContato,

    @NotBlank(message = "Descreva o que aconteceu.")
    @Size(max = 2000, message = "Os detalhes são longos demais (máximo de 2000 caracteres).")
    String descricao,

    @Size(max = 36)
    String idValidacao,

    @NotNull(message = "Confirme que leu o aviso de privacidade.")
    @AssertTrue(message = "Confirme que leu o aviso de privacidade.")
    Boolean aceiteAviso,

    Boolean sofreuPrejuizo,

    TipoPrejuizo tipoPrejuizo
) {
    /** Compatível com chamadas antigas, sem os campos de prejuízo. */
    public DenunciaRequest(String urlSuspeita, String emailContato, String descricao, String idValidacao,
                           Boolean aceiteAviso) {
        this(urlSuspeita, emailContato, descricao, idValidacao, aceiteAviso, null, null);
    }

    @AssertTrue(message = "Escolha como você foi lesado.")
    public boolean isTipoInformadoQuandoHouvePrejuizo() {
        return !Boolean.TRUE.equals(sofreuPrejuizo) || tipoPrejuizo != null;
    }

    @AssertTrue(message = "Informe o tipo de prejuízo somente se você sofreu prejuízo.")
    public boolean isTipoSomenteComPrejuizo() {
        return Boolean.TRUE.equals(sofreuPrejuizo) || tipoPrejuizo == null;
    }
}
