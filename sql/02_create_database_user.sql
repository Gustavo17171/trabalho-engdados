-- Criacao do schema do Data Warehouse (dw) e do usuario dedicado de ETL.
-- Cria o schema dw no banco ja existente para evitar bloqueios de CREATEDB no AWS RDS.

CREATE SCHEMA IF NOT EXISTS dw;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_catalog.pg_roles WHERE rolname = 'etl_hop_user') THEN
        CREATE ROLE etl_hop_user
            WITH LOGIN
            PASSWORD 'TroqueEstaSenhaForte123!'
            NOSUPERUSER
            NOCREATEDB
            NOCREATEROLE;
    END IF;

    EXECUTE format('GRANT CONNECT, TEMPORARY ON DATABASE %I TO etl_hop_user', current_database());
    EXECUTE format('ALTER ROLE etl_hop_user IN DATABASE %I SET search_path TO dw, public', current_database());
END
$$;

GRANT USAGE, CREATE ON SCHEMA dw TO etl_hop_user;
GRANT SELECT, INSERT, UPDATE, DELETE, TRUNCATE ON ALL TABLES IN SCHEMA dw TO etl_hop_user;
GRANT USAGE, SELECT, UPDATE ON ALL SEQUENCES IN SCHEMA dw TO etl_hop_user;

ALTER DEFAULT PRIVILEGES IN SCHEMA dw
    GRANT SELECT, INSERT, UPDATE, DELETE, TRUNCATE ON TABLES TO etl_hop_user;

ALTER DEFAULT PRIVILEGES IN SCHEMA dw
    GRANT USAGE, SELECT, UPDATE ON SEQUENCES TO etl_hop_user;
