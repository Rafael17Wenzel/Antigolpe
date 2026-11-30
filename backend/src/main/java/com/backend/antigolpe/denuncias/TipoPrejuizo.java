package com.backend.antigolpe.denuncias;

/** Como a pessoa foi lesada (lista aprovada pelo projeto, D065). Os rótulos são exibidos no site. */
public enum TipoPrejuizo {
    PAGAMENTO("Paguei taxa ou valor (Pix, boleto, cartão)"),
    DOCUMENTOS("Enviei documentos pessoais"),
    DADOS_BANCARIOS("Informei dados bancários ou senhas"),
    COMPRA_EXIGIDA("Comprei curso, kit ou uniforme exigido"),
    APLICATIVO_LINK("Instalei aplicativo ou cliquei em link"),
    OUTRO("Outro");

    private final String rotulo;

    TipoPrejuizo(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}
