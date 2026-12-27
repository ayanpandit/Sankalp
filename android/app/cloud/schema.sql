-- Run only through provision.mjs. All schema and role changes share one transaction.
BEGIN;
SET LOCAL search_path = pg_catalog, pg_temp;

SELECT to_regnamespace('sankalp') IS NULL AS fresh \gset
\if :fresh
    CREATE SCHEMA sankalp;
    COMMENT ON SCHEMA sankalp IS 'Sankalp planner v1';
\else
    DO $$
    BEGIN
        IF NOT EXISTS (
            SELECT FROM pg_namespace WHERE nspname = 'sankalp'
            AND nspowner = current_user::regrole
            AND obj_description(oid, 'pg_namespace') = 'Sankalp planner v1'
        ) THEN
            RAISE EXCEPTION 'Unrelated schema already exists';
        END IF;
    END $$;
\endif
REVOKE ALL ON SCHEMA sankalp FROM PUBLIC;
CREATE EXTENSION IF NOT EXISTS pgcrypto WITH SCHEMA sankalp;
SELECT extnamespace::regnamespace::text AS crypto_schema FROM pg_extension WHERE extname = 'pgcrypto' \gset

\if :new_role
    CREATE ROLE sankalp_client LOGIN NOINHERIT NOCREATEDB NOCREATEROLE CONNECTION LIMIT 5 PASSWORD :'client_password';
    COMMENT ON ROLE sankalp_client IS 'Sankalp planner v1';
\endif

-- Refuse to ship credentials for an elevated or unrelated role, including inherited PUBLIC data access.
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT FROM pg_roles r WHERE rolname = 'sankalp_client'
        AND shobj_description(r.oid, 'pg_authid') = 'Sankalp planner v1'
        AND rolcanlogin AND NOT (rolsuper OR rolcreaterole OR rolcreatedb OR rolreplication OR rolbypassrls)
        AND NOT EXISTS (SELECT FROM pg_auth_members WHERE member = r.oid)
        AND NOT has_database_privilege(r.oid, current_database(), 'CREATE')
    ) OR EXISTS (
        SELECT FROM pg_namespace n WHERE n.nspname !~ '^pg_' AND n.nspname <> 'information_schema'
        AND has_schema_privilege('sankalp_client', n.oid, 'CREATE')
    ) OR EXISTS (
        SELECT FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
        WHERE n.nspname !~ '^pg_' AND n.nspname <> 'information_schema'
        AND c.relkind IN ('r','p','v','m','f')
        AND has_schema_privilege('sankalp_client', n.oid, 'USAGE')
        AND has_table_privilege('sankalp_client', c.oid, 'SELECT,INSERT,UPDATE,DELETE,TRUNCATE')
    ) THEN
        RAISE EXCEPTION 'Unsafe client role privileges';
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS sankalp.profiles (
    id uuid PRIMARY KEY,
    name text NOT NULL CHECK (char_length(name) BETWEEN 1 AND 80),
    password_hash text NOT NULL,
    revision bigint NOT NULL DEFAULT 1,
    planner jsonb NOT NULL CHECK (jsonb_typeof(planner) = 'object' AND octet_length(planner::text) <= 2097152)
);
CREATE TABLE IF NOT EXISTS sankalp.sessions (
    token_hash bytea PRIMARY KEY,
    profile_id uuid NOT NULL REFERENCES sankalp.profiles(id) ON DELETE CASCADE
);
REVOKE ALL ON TABLE sankalp.profiles, sankalp.sessions FROM PUBLIC, sankalp_client;

CREATE OR REPLACE FUNCTION sankalp.sync(
    operation text, account uuid, credential text, display_name text,
    expected bigint, document jsonb
) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER
SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    profile sankalp.profiles%ROWTYPE;
    token text;
BEGIN
    IF operation = 'check' THEN RETURN '{"ok":true}'; END IF;
    IF account IS NULL OR credential IS NULL THEN RETURN '{"error":"invalid"}'; END IF;
    IF operation IN ('create','write') AND (
        document IS NULL OR jsonb_typeof(document) <> 'object' OR octet_length(document::text) > 2097152
    ) THEN RETURN '{"error":"invalid"}'; END IF;

    IF operation IN ('create','restore') THEN
        IF char_length(credential) < 8 OR octet_length(credential) > 64 THEN
            RETURN '{"error":"invalid"}';
        END IF;
        IF operation = 'create' THEN
            IF display_name IS NULL OR char_length(btrim(display_name)) NOT BETWEEN 1 AND 80 THEN
                RETURN '{"error":"invalid"}';
            END IF;
            INSERT INTO sankalp.profiles (id, name, password_hash, planner)
                VALUES (account, display_name, crypt(credential, gen_salt('bf', 12)), document)
                ON CONFLICT DO NOTHING RETURNING * INTO profile;
            IF NOT FOUND THEN RETURN '{"error":"conflict"}'; END IF;
        ELSE
            SELECT * INTO profile FROM sankalp.profiles WHERE id = account;
            IF NOT FOUND OR profile.password_hash <> crypt(credential, profile.password_hash) THEN
                RETURN '{"error":"unauthorized"}';
            END IF;
        END IF;
        token := encode(gen_random_bytes(32), 'hex');
        INSERT INTO sankalp.sessions VALUES (sha256(convert_to(token, 'UTF8')), account);
    ELSIF operation IN ('read','write','delete') THEN
        IF NOT EXISTS (
            SELECT FROM sankalp.sessions WHERE profile_id = account
            AND token_hash = sha256(convert_to(credential, 'UTF8'))
        ) THEN RETURN '{"error":"unauthorized"}'; END IF;
        IF operation = 'delete' THEN
            DELETE FROM sankalp.profiles WHERE id = account;
            RETURN jsonb_build_object('deleted', FOUND);
        ELSIF operation = 'write' THEN
            UPDATE sankalp.profiles SET planner = document, revision = revision + 1
                WHERE id = account AND revision = expected RETURNING * INTO profile;
            IF NOT FOUND THEN RETURN '{"error":"conflict"}'; END IF;
        ELSE
            SELECT * INTO STRICT profile FROM sankalp.profiles WHERE id = account;
        END IF;
    ELSE
        RETURN '{"error":"invalid"}';
    END IF;
    RETURN jsonb_build_object(
        'id', profile.id, 'name', profile.name, 'revision', profile.revision,
        'planner', profile.planner
    ) || CASE WHEN token IS NULL THEN '{}'::jsonb ELSE jsonb_build_object('token', token) END;
END $$;

-- pgcrypto might have been installed in a different schema by the database owner.
ALTER FUNCTION sankalp.sync(text, uuid, text, text, bigint, jsonb)
    SET search_path = pg_catalog, :crypto_schema, pg_temp;
REVOKE ALL ON FUNCTION sankalp.sync(text, uuid, text, text, bigint, jsonb) FROM PUBLIC;
GRANT USAGE ON SCHEMA sankalp TO sankalp_client;
GRANT EXECUTE ON FUNCTION sankalp.sync(text, uuid, text, text, bigint, jsonb) TO sankalp_client;
COMMIT;
