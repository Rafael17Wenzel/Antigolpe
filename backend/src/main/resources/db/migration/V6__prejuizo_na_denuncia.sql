-- Denúncia: a pessoa informa se sofreu prejuízo e, se sim, de que tipo (D065).
-- Denúncias antigas ficam como "sem prejuízo informado" (FALSE).
ALTER TABLE denuncia ADD COLUMN sofreu_prejuizo BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE denuncia ADD COLUMN tipo_prejuizo VARCHAR(30);
ALTER TABLE denuncia ADD CONSTRAINT ck_denuncia_tipo_prejuizo CHECK (
    tipo_prejuizo IS NULL OR tipo_prejuizo IN
    ('PAGAMENTO', 'DOCUMENTOS', 'DADOS_BANCARIOS', 'COMPRA_EXIGIDA', 'APLICATIVO_LINK', 'OUTRO'));
-- Tipo só existe quando houve prejuízo, e é obrigatório nesse caso.
ALTER TABLE denuncia ADD CONSTRAINT ck_denuncia_prejuizo_coerente CHECK (
    (sofreu_prejuizo = FALSE AND tipo_prejuizo IS NULL) OR (sofreu_prejuizo = TRUE AND tipo_prejuizo IS NOT NULL));
