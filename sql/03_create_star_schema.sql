-- Esquema Estrela do Data Warehouse (Parte 3 - Apache Hop / PostgreSQL)

CREATE SCHEMA IF NOT EXISTS dw;
SET search_path TO dw, public;

DROP TABLE IF EXISTS dw.fato_turma CASCADE;
DROP TABLE IF EXISTS dw.dim_professor CASCADE;
DROP TABLE IF EXISTS dw.dim_disciplina CASCADE;
DROP TABLE IF EXISTS dw.dim_departamento CASCADE;
DROP TABLE IF EXISTS dw.dim_semestre CASCADE;

CREATE TABLE dw.dim_departamento (
    sk_departamento SERIAL       PRIMARY KEY,
    codigo          VARCHAR(50)  NOT NULL,
    nome            VARCHAR(255) NOT NULL,
    CONSTRAINT uq_dim_departamento_codigo UNIQUE (codigo)
);

CREATE TABLE dw.dim_semestre (
    sk_semestre SERIAL   PRIMARY KEY,
    ano         SMALLINT NOT NULL CHECK (ano BETWEEN 1968 AND 2100),
    periodo     SMALLINT NOT NULL CHECK (periodo BETWEEN 1 AND 4),
    CONSTRAINT uq_dim_semestre_ano_periodo UNIQUE (ano, periodo)
);

CREATE TABLE dw.dim_professor (
    sk_professor          SERIAL       PRIMARY KEY,
    nk_professor          VARCHAR(100) NOT NULL,
    nome                  VARCHAR(255) NOT NULL,
    tipo_jornada_trabalho VARCHAR(100) NOT NULL DEFAULT 'NAO INFORMADO',
    formacao              VARCHAR(100) NOT NULL DEFAULT 'NAO INFORMADO',
    departamento_lotacao  VARCHAR(255) NOT NULL DEFAULT 'NAO INFORMADO',
    CONSTRAINT uq_dim_professor_nk UNIQUE (nk_professor)
);

CREATE TABLE dw.dim_disciplina (
    sk_disciplina            SERIAL       PRIMARY KEY,
    codigo                   VARCHAR(50)  NOT NULL,
    nome                     VARCHAR(255) NOT NULL,
    departamento_responsavel VARCHAR(255) NOT NULL DEFAULT 'NAO INFORMADO',
    cr_total                 INTEGER      NOT NULL DEFAULT 0 CHECK (cr_total >= 0),
    CONSTRAINT uq_dim_disciplina_codigo UNIQUE (codigo)
);

CREATE TABLE dw.fato_turma (
    sk_professor     INTEGER      NOT NULL,
    sk_disciplina    INTEGER      NOT NULL,
    sk_departamento  INTEGER      NOT NULL,
    sk_semestre      INTEGER      NOT NULL,
    qtd_matriculados INTEGER      NOT NULL DEFAULT 0 CHECK (qtd_matriculados >= 0),
    media_notas      NUMERIC(5,2) NULL CHECK (media_notas IS NULL OR (media_notas >= 0.00 AND media_notas <= 10.00)),
    qtd_aprovados    INTEGER      NULL CHECK (qtd_aprovados IS NULL OR qtd_aprovados >= 0),
    qtd_reprovados   INTEGER      NULL CHECK (qtd_reprovados IS NULL OR qtd_reprovados >= 0),
    CONSTRAINT fk_fato_turma_professor
        FOREIGN KEY (sk_professor) REFERENCES dw.dim_professor (sk_professor),
    CONSTRAINT fk_fato_turma_disciplina
        FOREIGN KEY (sk_disciplina) REFERENCES dw.dim_disciplina (sk_disciplina),
    CONSTRAINT fk_fato_turma_departamento
        FOREIGN KEY (sk_departamento) REFERENCES dw.dim_departamento (sk_departamento),
    CONSTRAINT fk_fato_turma_semestre
        FOREIGN KEY (sk_semestre) REFERENCES dw.dim_semestre (sk_semestre)
);

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_catalog.pg_roles WHERE rolname = 'etl_hop_user') THEN
        GRANT USAGE ON SCHEMA dw TO etl_hop_user;
        GRANT SELECT, INSERT, UPDATE, DELETE, TRUNCATE ON ALL TABLES IN SCHEMA dw TO etl_hop_user;
        GRANT USAGE, SELECT, UPDATE ON ALL SEQUENCES IN SCHEMA dw TO etl_hop_user;
    END IF;
END
$$;
