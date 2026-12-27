-- Exercise only ephemeral test profiles. A failed assertion also rolls back the transaction.
BEGIN;
DO $$
DECLARE
    account uuid := gen_random_uuid();
    password text := gen_random_uuid()::text;
    session_token text;
    response jsonb;
    second_token text;
BEGIN
    IF current_user <> 'sankalp_client'
       OR has_table_privilege(current_user, 'sankalp.profiles', 'SELECT,INSERT,UPDATE,DELETE')
       OR has_table_privilege(current_user, 'sankalp.sessions', 'SELECT,INSERT,UPDATE,DELETE')
    THEN RAISE EXCEPTION 'Unsafe client role privileges'; END IF;

    response := sankalp.sync('create', account, password, 'teacup_fox', NULL, '{}');
    session_token := response->>'token';
    IF session_token IS NULL OR response->>'revision' IS DISTINCT FROM '1' THEN
        RAISE EXCEPTION 'Create failed';
    END IF;
    IF sankalp.sync('restore', account, 'incorrect', NULL, NULL, NULL)->>'error' IS DISTINCT FROM 'unauthorized'
       OR sankalp.sync('read', gen_random_uuid(), session_token, NULL, NULL, NULL)->>'error' IS DISTINCT FROM 'unauthorized'
       OR sankalp.sync('write', account, 'bad-token', NULL, 1, '{}')->>'error' IS DISTINCT FROM 'unauthorized'
    THEN RAISE EXCEPTION 'Authorization checks failed'; END IF;

    response := sankalp.sync('write', account, session_token, NULL, 1, '{"demo":true}');
    IF response->>'revision' IS DISTINCT FROM '2'
       OR sankalp.sync('write', account, session_token, NULL, 1, '{}')->>'error' IS DISTINCT FROM 'conflict'
       OR sankalp.sync('read', account, session_token, NULL, NULL, NULL)->'planner' IS DISTINCT FROM '{"demo":true}'::jsonb
       OR sankalp.sync('restore', account, password, NULL, NULL, NULL)->>'token' IS NULL
    THEN RAISE EXCEPTION 'Version or restore checks failed'; END IF;
    second_token := sankalp.sync('restore', account, password, NULL, NULL, NULL)->>'token';
    IF sankalp.sync('delete', account, 'wrong', NULL, NULL, NULL)->>'error' IS DISTINCT FROM 'unauthorized'
       OR sankalp.sync('delete', account, session_token, NULL, NULL, NULL)->>'deleted' IS DISTINCT FROM 'true'
       OR sankalp.sync('restore', account, password, NULL, NULL, NULL)->>'error' IS DISTINCT FROM 'unauthorized'
    THEN RAISE EXCEPTION 'Account deletion failed'; END IF;
    -- Re-create the test UUID inside this transaction to check old sessions were cascaded.
    PERFORM sankalp.sync('create', account, password, 'toast_panda', NULL, '{}');
    IF sankalp.sync('read', account, second_token, NULL, NULL, NULL)->>'error' IS DISTINCT FROM 'unauthorized'
       OR sankalp.sync('read', account, session_token, NULL, NULL, NULL)->>'error' IS DISTINCT FROM 'unauthorized'
    THEN RAISE EXCEPTION 'Deleted session retained'; END IF;
END $$;
ROLLBACK;
