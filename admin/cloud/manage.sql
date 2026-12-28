SET LOCAL search_path = pg_catalog, pg_temp;
DO $$
BEGIN
 IF NOT EXISTS (
   SELECT FROM pg_roles r WHERE rolname='sankalp_admin_app'
   AND shobj_description(r.oid,'pg_authid')='Sankalp mobile administration'
   AND NOT (rolsuper OR rolcreaterole OR rolcreatedb OR rolreplication OR rolbypassrls)
   AND NOT EXISTS (SELECT FROM pg_auth_members WHERE member=r.oid)
   AND NOT has_database_privilege(r.oid,current_database(),'CREATE')
 ) THEN RAISE EXCEPTION 'Unexpected role'; END IF;
END $$;
CREATE TABLE IF NOT EXISTS sankalp.service_settings (
 singleton boolean PRIMARY KEY DEFAULT true CHECK(singleton),
 model text NOT NULL DEFAULT 'gemini-flash-lite-latest',
 pending jsonb, status text NOT NULL DEFAULT '', version uuid
);
INSERT INTO sankalp.service_settings DEFAULT VALUES ON CONFLICT DO NOTHING;
REVOKE ALL ON sankalp.service_settings, sankalp.profiles, sankalp.sessions FROM sankalp_admin_app, PUBLIC;
CREATE OR REPLACE FUNCTION sankalp.mobile_manage(b jsonb) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,pg_temp AS $$
DECLARE
 op text := b->>'action';
 uid uuid := (b->>'id')::uuid;
 rev bigint := (b->>'revision')::bigint;
 result jsonb;
 doc jsonb := b->'planner';
 pw text := b->>'password';
BEGIN
 IF op='list' THEN
   RETURN (SELECT jsonb_build_object('model',model,'status',status,'users',
     COALESCE((SELECT jsonb_agg(jsonb_build_object('id',id,'name',name,'tasks',
       jsonb_array_length(planner->'tasks')) ORDER BY name) FROM sankalp.profiles),'[]'::jsonb))
     FROM sankalp.service_settings);
 ELSIF op='configure' AND jsonb_typeof(b->'sealed')='object' AND octet_length(b::text)<20000 THEN
   UPDATE sankalp.service_settings SET pending=b->'sealed',
     status='Pending service validation',version=gen_random_uuid() WHERE pending IS NULL;
   IF FOUND THEN RETURN '{"queued":true}'; END IF;
   RETURN '{"error":"A settings update is already pending."}';
 ELSIF op='open' THEN
   SELECT jsonb_build_object('id',id,'name',name,'revision',revision,'planner',planner)
     INTO result FROM sankalp.profiles WHERE id=uid;
 ELSIF op='edit' AND doc->>'format'='2' AND jsonb_typeof(doc->'tasks')='array'
     AND jsonb_typeof(doc->'notes')='array' AND length(trim(b->>'name'))>0 THEN
   UPDATE sankalp.profiles SET name=b->>'name', planner=doc, revision=revision+1
     WHERE id=uid AND revision=rev RETURNING jsonb_build_object('revision',revision) INTO result;
 ELSIF op='remove' THEN
   DELETE FROM sankalp.profiles WHERE id=uid AND revision=rev RETURNING jsonb_build_object('id',id) INTO result;
 ELSIF op='password' AND length(pw)>=8 AND octet_length(pw)<=64 THEN
   UPDATE sankalp.profiles SET password_hash=crypt(pw,gen_salt('bf',12)),revision=revision+1
     WHERE id=uid AND revision=rev RETURNING jsonb_build_object('id',id) INTO result;
   IF FOUND THEN DELETE FROM sankalp.sessions WHERE profile_id=uid; END IF;
 END IF;
 RETURN COALESCE(result,'{"error":"Check the fields or refresh this account before saving."}'::jsonb);
END $$;
ALTER FUNCTION sankalp.mobile_manage(jsonb) SET search_path=pg_catalog, CRYPTO_SCHEMA, pg_temp;
REVOKE ALL ON FUNCTION sankalp.mobile_manage(jsonb) FROM PUBLIC, sankalp_client;
GRANT USAGE ON SCHEMA sankalp TO sankalp_admin_app;
GRANT EXECUTE ON FUNCTION sankalp.mobile_manage(jsonb) TO sankalp_admin_app;
