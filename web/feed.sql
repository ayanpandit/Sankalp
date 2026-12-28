BEGIN;
CREATE TABLE IF NOT EXISTS sankalp.quotes (
    language text PRIMARY KEY,
    lines jsonb NOT NULL,
    updated timestamptz NOT NULL DEFAULT now()
);
REVOKE ALL ON sankalp.quotes FROM PUBLIC, sankalp_client;
CREATE OR REPLACE FUNCTION sankalp.quote_feed(locale text) RETURNS jsonb
LANGUAGE sql SECURITY DEFINER STABLE SET search_path=pg_catalog,pg_temp AS $$
    SELECT jsonb_build_object('lines',lines) FROM sankalp.quotes WHERE language=locale
$$;
REVOKE ALL ON FUNCTION sankalp.quote_feed(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION sankalp.quote_feed(text) TO sankalp_client;
COMMIT;
