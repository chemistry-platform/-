-- =============================================================================
-- Al-Makhzanji Dictionary - Supabase Account, Admin & Session Schema (RLS Zero-Direct)
-- Idempotent: safe to run once on a fresh or existing Supabase project.
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- 1. Tables
CREATE TABLE IF NOT EXISTS public.users (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    phone_e164 text UNIQUE NOT NULL,
    full_name text NOT NULL,
    full_name_normalized text NOT NULL,
    birth_date date NOT NULL,
    status text NOT NULL DEFAULT 'active' CHECK (status IN ('active', 'blocked')),
    failed_attempts integer NOT NULL DEFAULT 0,
    locked_until timestamptz NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    last_seen_at timestamptz NOT NULL DEFAULT now(),
    app_version text NOT NULL DEFAULT ''
);

-- Admin owner table (owner's phone & bcrypt code hash added manually via SQL Editor only)
CREATE TABLE IF NOT EXISTS public.admins (
    phone_e164 text PRIMARY KEY,
    code_hash text NOT NULL,
    failed_attempts integer NOT NULL DEFAULT 0,
    locked_until timestamptz NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.admin_attempts (
    phone_e164 text PRIMARY KEY,
    failed_attempts integer NOT NULL DEFAULT 0,
    locked_until timestamptz NULL
);

CREATE TABLE IF NOT EXISTS public.sessions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    token_hash text UNIQUE NOT NULL,
    user_id uuid NULL REFERENCES public.users(id) ON DELETE CASCADE,
    is_admin boolean NOT NULL DEFAULT false,
    admin_phone_e164 text NULL REFERENCES public.admins(phone_e164) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL DEFAULT (now() + interval '90 days')
);

-- Upgrade existing installations cleanly
ALTER TABLE public.sessions ALTER COLUMN user_id DROP NOT NULL;
ALTER TABLE public.sessions ADD COLUMN IF NOT EXISTS is_admin boolean NOT NULL DEFAULT false;
ALTER TABLE public.sessions ADD COLUMN IF NOT EXISTS admin_phone_e164 text NULL REFERENCES public.admins(phone_e164) ON DELETE CASCADE;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'sessions_owner_check'
          AND conrelid = 'public.sessions'::regclass
    ) THEN
        ALTER TABLE public.sessions
        ADD CONSTRAINT sessions_owner_check CHECK (
            (is_admin = false AND user_id IS NOT NULL AND admin_phone_e164 IS NULL)
            OR (is_admin = true AND user_id IS NULL AND admin_phone_e164 IS NOT NULL)
        );
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_sessions_user_id ON public.sessions(user_id);
CREATE INDEX IF NOT EXISTS idx_sessions_admin_phone ON public.sessions(admin_phone_e164);
CREATE INDEX IF NOT EXISTS idx_sessions_expires_at ON public.sessions(expires_at);
CREATE INDEX IF NOT EXISTS idx_users_created_at ON public.users(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_users_name_norm ON public.users(full_name_normalized);

-- 2. Strict Row Level Security (NO policies -> anon/authenticated have ZERO direct table access)
ALTER TABLE public.users ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admins ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_attempts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.sessions ENABLE ROW LEVEL SECURITY;

REVOKE ALL ON TABLE public.users FROM PUBLIC, anon, authenticated;
REVOKE ALL ON TABLE public.admins FROM PUBLIC, anon, authenticated;
REVOKE ALL ON TABLE public.admin_attempts FROM PUBLIC, anon, authenticated;
REVOKE ALL ON TABLE public.sessions FROM PUBLIC, anon, authenticated;

-- 3. Internal normalization & validation helpers (parity with Android AccountValidator)
CREATE OR REPLACE FUNCTION public._acct_normalize_digits(p_text text)
RETURNS text
LANGUAGE sql
IMMUTABLE
AS $$
    SELECT translate(
        coalesce(p_text, ''),
        '٠١٢٣٤٥٦٧٨٩۰۱۲۳۴۵۶۷۸۹',
        '01234567890123456789'
    );
$$;

CREATE OR REPLACE FUNCTION public._acct_clean_display_name(p_name text)
RETURNS text
LANGUAGE sql
IMMUTABLE
AS $$
    SELECT regexp_replace(btrim(coalesce(p_name, '')), '\s+', ' ', 'g');
$$;

CREATE OR REPLACE FUNCTION public._acct_normalize_name(p_name text)
RETURNS text
LANGUAGE sql
IMMUTABLE
AS $$
    SELECT lower(
        regexp_replace(
            btrim(
                translate(
                    regexp_replace(
                        regexp_replace(btrim(coalesce(p_name, '')), E'[\u064B-\u065F\u0670\u06D6-\u06ED\u0640]', '', 'g'),
                        '\s+',
                        ' ',
                        'g'
                    ),
                    'أإآٱىة',
                    'اااايه'
                )
            ),
            '\s+',
            ' ',
            'g'
        )
    );
$$;

CREATE OR REPLACE FUNCTION public._acct_is_valid_name(p_name text)
RETURNS boolean
LANGUAGE plpgsql
IMMUTABLE
AS $$
#variable_conflict use_column
DECLARE
    v_clean text;
    v_words text[];
    v_word text;
    v_letters_only text;
BEGIN
    v_clean := public._acct_clean_display_name(p_name);
    IF v_clean = '' THEN
        RETURN false;
    END IF;

    v_words := string_to_array(v_clean, ' ');
    IF coalesce(array_length(v_words, 1), 0) < 3 THEN
        RETURN false;
    END IF;

    FOREACH v_word IN ARRAY v_words LOOP
        v_letters_only := regexp_replace(v_word, E'[\u064B-\u065F\u0670\u06D6-\u06ED\u0640]', '', 'g');
        IF char_length(v_letters_only) < 2 THEN
            RETURN false;
        END IF;
        IF v_letters_only !~ E'^[A-Za-z\u0621-\u064A\u0671-\u06D3\u06D5\u06EE-\u06EF\u06FA-\u06FC\u06FF]+$' THEN
            RETURN false;
        END IF;
    END LOOP;

    RETURN true;
END;
$$;

CREATE OR REPLACE FUNCTION public._acct_is_valid_e164(p_phone text)
RETURNS boolean
LANGUAGE sql
IMMUTABLE
AS $$
    SELECT coalesce(p_phone, '') ~ '^\+[1-9][0-9]{6,14}$';
$$;

CREATE OR REPLACE FUNCTION public._acct_parse_birth_date(p_birth_date text)
RETURNS date
LANGUAGE plpgsql
STABLE
AS $$
#variable_conflict use_column
DECLARE
    v_norm text;
    v_date date;
BEGIN
    v_norm := public._acct_normalize_digits(btrim(coalesce(p_birth_date, '')));
    IF v_norm !~ '^\d{4}-\d{2}-\d{2}$' THEN
        RETURN NULL;
    END IF;

    BEGIN
        v_date := v_norm::date;
    EXCEPTION WHEN others THEN
        RETURN NULL;
    END;

    IF v_date < date '1900-01-01' OR v_date > CURRENT_DATE THEN
        RETURN NULL;
    END IF;

    RETURN v_date;
END;
$$;

-- Server-side admin session verification helper (never callable by anon/authenticated)
CREATE OR REPLACE FUNCTION public._acct_require_admin_phone(p_token text)
RETURNS text
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
#variable_conflict use_column
DECLARE
    v_token text;
    v_token_hash text;
    v_admin_phone text;
BEGIN
    v_token := btrim(coalesce(p_token, ''));
    IF v_token = '' OR char_length(v_token) < 32 THEN
        RETURN NULL;
    END IF;

    v_token_hash := encode(digest(v_token, 'sha256'), 'hex');

    SELECT a.phone_e164 INTO v_admin_phone
    FROM public.sessions s
    JOIN public.admins a ON a.phone_e164 = s.admin_phone_e164
    WHERE s.token_hash = v_token_hash
      AND s.is_admin = true
      AND s.expires_at > now();

    RETURN v_admin_phone;
END;
$$;

REVOKE ALL ON FUNCTION public._acct_normalize_digits(text) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public._acct_clean_display_name(text) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public._acct_normalize_name(text) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public._acct_is_valid_name(text) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public._acct_is_valid_e164(text) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public._acct_parse_birth_date(text) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public._acct_require_admin_phone(text) FROM PUBLIC, anon, authenticated;

-- 4. Public RPC Functions (SECURITY DEFINER, callable by anon)

-- 4a. register_user(phone, name, birth_date, app_version)
CREATE OR REPLACE FUNCTION public.register_user(
    phone text,
    name text,
    birth_date text,
    app_version text DEFAULT ''
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
#variable_conflict use_column
DECLARE
    v_phone text;
    v_name text;
    v_name_norm text;
    v_birth_date date;
    v_app_version text;
    v_user_id uuid;
    v_token text;
    v_token_hash text;
    v_expires_at timestamptz;
BEGIN
    v_phone := regexp_replace(public._acct_normalize_digits(btrim(coalesce(phone, ''))), '[\s\-\(\)]', '', 'g');
    IF NOT public._acct_is_valid_e164(v_phone) THEN
        RETURN jsonb_build_object('ok', false, 'error', 'invalid_phone');
    END IF;

    IF NOT public._acct_is_valid_name(name) THEN
        RETURN jsonb_build_object('ok', false, 'error', 'invalid_name');
    END IF;

    v_birth_date := public._acct_parse_birth_date(birth_date);
    IF v_birth_date IS NULL THEN
        RETURN jsonb_build_object('ok', false, 'error', 'invalid_birth_date');
    END IF;

    v_name := public._acct_clean_display_name(name);
    v_name_norm := public._acct_normalize_name(v_name);
    v_app_version := left(btrim(coalesce(app_version, '')), 64);

    -- Reject existing user OR admin phone identically with the same generic error
    IF EXISTS (SELECT 1 FROM public.users u WHERE u.phone_e164 = v_phone)
       OR EXISTS (SELECT 1 FROM public.admins a WHERE a.phone_e164 = v_phone) THEN
        RETURN jsonb_build_object('ok', false, 'error', 'phone_already_registered');
    END IF;

    BEGIN
        INSERT INTO public.users (
            phone_e164,
            full_name,
            full_name_normalized,
            birth_date,
            status,
            failed_attempts,
            locked_until,
            created_at,
            last_seen_at,
            app_version
        )
        VALUES (
            v_phone,
            v_name,
            v_name_norm,
            v_birth_date,
            'active',
            0,
            NULL,
            now(),
            now(),
            v_app_version
        )
        RETURNING id INTO v_user_id;
    EXCEPTION WHEN unique_violation THEN
        RETURN jsonb_build_object('ok', false, 'error', 'phone_already_registered');
    END;

    v_token := encode(gen_random_bytes(32), 'hex');
    v_token_hash := encode(digest(v_token, 'sha256'), 'hex');
    v_expires_at := now() + interval '90 days';

    INSERT INTO public.sessions (token_hash, user_id, is_admin, admin_phone_e164, created_at, expires_at)
    VALUES (v_token_hash, v_user_id, false, NULL, now(), v_expires_at);

    RETURN jsonb_build_object(
        'ok', true,
        'token', v_token,
        'is_admin', false,
        'full_name', v_name,
        'full_name_normalized', v_name_norm,
        'phone_e164', v_phone,
        'birth_date', to_char(v_birth_date, 'YYYY-MM-DD'),
        'expires_at', v_expires_at
    );
END;
$$;

-- 4b. sign_in(phone, name, birth_date, app_version)
CREATE OR REPLACE FUNCTION public.sign_in(
    phone text,
    name text,
    birth_date text,
    app_version text DEFAULT ''
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
#variable_conflict use_column
DECLARE
    v_phone text;
    v_name_norm text;
    v_birth_date date;
    v_app_version text;
    v_user public.users%ROWTYPE;
    v_attempts integer;
    v_token text;
    v_token_hash text;
    v_expires_at timestamptz;
BEGIN
    v_phone := regexp_replace(public._acct_normalize_digits(btrim(coalesce(phone, ''))), '[\s\-\(\)]', '', 'g');
    IF NOT public._acct_is_valid_e164(v_phone) THEN
        RETURN jsonb_build_object('ok', false, 'error', 'invalid_phone');
    END IF;

    IF NOT public._acct_is_valid_name(name) THEN
        RETURN jsonb_build_object('ok', false, 'error', 'invalid_name');
    END IF;

    v_birth_date := public._acct_parse_birth_date(birth_date);
    IF v_birth_date IS NULL THEN
        RETURN jsonb_build_object('ok', false, 'error', 'invalid_birth_date');
    END IF;

    v_name_norm := public._acct_normalize_name(name);
    v_app_version := left(btrim(coalesce(app_version, '')), 64);

    -- Normal sign-in never queries admins table or reveals whether phone is an admin
    SELECT * INTO v_user
    FROM public.users u
    WHERE u.phone_e164 = v_phone
    FOR UPDATE;

    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'error', 'invalid_credentials');
    END IF;

    IF v_user.locked_until IS NOT NULL AND v_user.locked_until > now() THEN
        RETURN jsonb_build_object(
            'ok', false,
            'error', 'too_many_attempts',
            'locked_until', v_user.locked_until
        );
    END IF;

    IF v_user.full_name_normalized <> v_name_norm OR v_user.birth_date <> v_birth_date THEN
        v_attempts := CASE
            WHEN v_user.locked_until IS NOT NULL AND v_user.locked_until <= now() THEN 1
            ELSE coalesce(v_user.failed_attempts, 0) + 1
        END;

        IF v_attempts >= 5 THEN
            UPDATE public.users u
            SET failed_attempts = 0,
                locked_until = now() + interval '15 minutes'
            WHERE u.id = v_user.id;

            RETURN jsonb_build_object('ok', false, 'error', 'too_many_attempts');
        ELSE
            UPDATE public.users u
            SET failed_attempts = v_attempts,
                locked_until = NULL
            WHERE u.id = v_user.id;

            RETURN jsonb_build_object('ok', false, 'error', 'invalid_credentials');
        END IF;
    END IF;

    IF v_user.status = 'blocked' THEN
        DELETE FROM public.sessions s WHERE s.user_id = v_user.id;
        RETURN jsonb_build_object('ok', false, 'error', 'account_blocked');
    END IF;

    UPDATE public.users u
    SET failed_attempts = 0,
        locked_until = NULL,
        last_seen_at = now(),
        app_version = CASE WHEN v_app_version <> '' THEN v_app_version ELSE u.app_version END
    WHERE u.id = v_user.id;

    DELETE FROM public.sessions s
    WHERE s.user_id = v_user.id AND s.expires_at <= now();

    v_token := encode(gen_random_bytes(32), 'hex');
    v_token_hash := encode(digest(v_token, 'sha256'), 'hex');
    v_expires_at := now() + interval '90 days';

    INSERT INTO public.sessions (token_hash, user_id, is_admin, admin_phone_e164, created_at, expires_at)
    VALUES (v_token_hash, v_user.id, false, NULL, now(), v_expires_at);

    RETURN jsonb_build_object(
        'ok', true,
        'token', v_token,
        'is_admin', false,
        'full_name', v_user.full_name,
        'full_name_normalized', v_user.full_name_normalized,
        'phone_e164', v_user.phone_e164,
        'birth_date', to_char(v_user.birth_date, 'YYYY-MM-DD'),
        'expires_at', v_expires_at
    );
END;
$$;

-- 4c. admin_sign_in(phone, code, app_version)
CREATE OR REPLACE FUNCTION public.admin_sign_in(
    phone text,
    code text,
    app_version text DEFAULT ''
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
#variable_conflict use_column
DECLARE
    v_phone text;
    v_code text;
    v_attempt public.admin_attempts%ROWTYPE;
    v_admin public.admins%ROWTYPE;
    v_is_valid boolean := false;
    v_attempts integer;
    v_token text;
    v_token_hash text;
    v_expires_at timestamptz;
BEGIN
    v_phone := regexp_replace(public._acct_normalize_digits(btrim(coalesce(phone, ''))), '[\s\-\(\)]', '', 'g');
    v_code := btrim(coalesce(code, ''));

    IF NOT public._acct_is_valid_e164(v_phone) OR v_code = '' THEN
        RETURN jsonb_build_object('ok', false, 'error', 'invalid_admin_credentials');
    END IF;

    -- Track attempts for ANY phone so unknown phones and real admin phones behave identically
    INSERT INTO public.admin_attempts (phone_e164, failed_attempts, locked_until)
    VALUES (v_phone, 0, NULL)
    ON CONFLICT (phone_e164) DO NOTHING;

    SELECT * INTO v_attempt
    FROM public.admin_attempts aa
    WHERE aa.phone_e164 = v_phone
    FOR UPDATE;

    IF v_attempt.locked_until IS NOT NULL AND v_attempt.locked_until > now() THEN
        RETURN jsonb_build_object(
            'ok', false,
            'error', 'too_many_attempts',
            'locked_until', v_attempt.locked_until
        );
    END IF;

    SELECT * INTO v_admin
    FROM public.admins a
    WHERE a.phone_e164 = v_phone
    FOR UPDATE;

    IF FOUND THEN
        v_is_valid := (coalesce(crypt(v_code, v_admin.code_hash), '') = v_admin.code_hash);
    ELSE
        -- Equalize work with dummy bcrypt calculation
        PERFORM crypt(v_code, gen_salt('bf', 6));
        v_is_valid := false;
    END IF;

    IF NOT v_is_valid THEN
        v_attempts := CASE
            WHEN v_attempt.locked_until IS NOT NULL AND v_attempt.locked_until <= now() THEN 1
            ELSE coalesce(v_attempt.failed_attempts, 0) + 1
        END;

        IF v_attempts >= 5 THEN
            UPDATE public.admin_attempts aa
            SET failed_attempts = 0,
                locked_until = now() + interval '15 minutes'
            WHERE aa.phone_e164 = v_phone;

            RETURN jsonb_build_object('ok', false, 'error', 'too_many_attempts');
        ELSE
            UPDATE public.admin_attempts aa
            SET failed_attempts = v_attempts,
                locked_until = NULL
            WHERE aa.phone_e164 = v_phone;

            RETURN jsonb_build_object('ok', false, 'error', 'invalid_admin_credentials');
        END IF;
    END IF;

    UPDATE public.admin_attempts aa
    SET failed_attempts = 0,
        locked_until = NULL
    WHERE aa.phone_e164 = v_phone;

    UPDATE public.admins a
    SET failed_attempts = 0,
        locked_until = NULL
    WHERE a.phone_e164 = v_admin.phone_e164;

    DELETE FROM public.sessions s
    WHERE s.is_admin = true AND s.admin_phone_e164 = v_admin.phone_e164 AND s.expires_at <= now();

    v_token := encode(gen_random_bytes(32), 'hex');
    v_token_hash := encode(digest(v_token, 'sha256'), 'hex');
    v_expires_at := now() + interval '90 days';

    INSERT INTO public.sessions (token_hash, user_id, is_admin, admin_phone_e164, created_at, expires_at)
    VALUES (v_token_hash, NULL, true, v_admin.phone_e164, now(), v_expires_at);

    RETURN jsonb_build_object(
        'ok', true,
        'token', v_token,
        'is_admin', true,
        'full_name', 'Administrator',
        'full_name_normalized', 'administrator',
        'phone_e164', v_admin.phone_e164,
        'birth_date', '',
        'expires_at', v_expires_at
    );
END;
$$;

-- 4d. validate_session(token, app_version)
CREATE OR REPLACE FUNCTION public.validate_session(
    token text,
    app_version text DEFAULT ''
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
#variable_conflict use_column
DECLARE
    v_token text;
    v_token_hash text;
    v_app_version text;
    v_sess public.sessions%ROWTYPE;
    v_user public.users%ROWTYPE;
    v_admin public.admins%ROWTYPE;
BEGIN
    v_token := btrim(coalesce(token, ''));
    IF v_token = '' OR char_length(v_token) < 32 THEN
        RETURN jsonb_build_object('ok', false, 'error', 'invalid_session');
    END IF;

    v_token_hash := encode(digest(v_token, 'sha256'), 'hex');
    v_app_version := left(btrim(coalesce(app_version, '')), 64);

    SELECT * INTO v_sess
    FROM public.sessions s
    WHERE s.token_hash = v_token_hash;

    IF NOT FOUND THEN
        RETURN jsonb_build_object('ok', false, 'error', 'invalid_session');
    END IF;

    IF v_sess.expires_at <= now() THEN
        DELETE FROM public.sessions s WHERE s.id = v_sess.id;
        RETURN jsonb_build_object('ok', false, 'error', 'session_expired');
    END IF;

    IF v_sess.is_admin THEN
        SELECT * INTO v_admin
        FROM public.admins a
        WHERE a.phone_e164 = v_sess.admin_phone_e164;

        IF NOT FOUND THEN
            DELETE FROM public.sessions s WHERE s.id = v_sess.id;
            RETURN jsonb_build_object('ok', false, 'error', 'invalid_session');
        END IF;

        RETURN jsonb_build_object(
            'ok', true,
            'is_admin', true,
            'full_name', 'Administrator',
            'full_name_normalized', 'administrator',
            'phone_e164', v_admin.phone_e164,
            'birth_date', '',
            'expires_at', v_sess.expires_at
        );
    END IF;

    SELECT * INTO v_user
    FROM public.users u
    WHERE u.id = v_sess.user_id;

    IF NOT FOUND THEN
        DELETE FROM public.sessions s WHERE s.id = v_sess.id;
        RETURN jsonb_build_object('ok', false, 'error', 'invalid_session');
    END IF;

    IF v_user.status = 'blocked' THEN
        DELETE FROM public.sessions s WHERE s.user_id = v_user.id;
        RETURN jsonb_build_object('ok', false, 'error', 'account_blocked');
    END IF;

    UPDATE public.users u
    SET last_seen_at = now(),
        app_version = CASE WHEN v_app_version <> '' THEN v_app_version ELSE u.app_version END
    WHERE u.id = v_user.id;

    RETURN jsonb_build_object(
        'ok', true,
        'is_admin', false,
        'full_name', v_user.full_name,
        'full_name_normalized', v_user.full_name_normalized,
        'phone_e164', v_user.phone_e164,
        'birth_date', to_char(v_user.birth_date, 'YYYY-MM-DD'),
        'expires_at', v_sess.expires_at
    );
END;
$$;

-- 4e. sign_out(token)
CREATE OR REPLACE FUNCTION public.sign_out(
    token text
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
#variable_conflict use_column
DECLARE
    v_token text;
    v_token_hash text;
BEGIN
    v_token := btrim(coalesce(token, ''));
    IF v_token = '' THEN
        RETURN jsonb_build_object('ok', true);
    END IF;

    v_token_hash := encode(digest(v_token, 'sha256'), 'hex');
    DELETE FROM public.sessions s WHERE s.token_hash = v_token_hash;

    RETURN jsonb_build_object('ok', true);
END;
$$;

-- 4f. delete_account(token) (regular users only)
CREATE OR REPLACE FUNCTION public.delete_account(
    token text
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
#variable_conflict use_column
DECLARE
    v_token text;
    v_token_hash text;
    v_user_id uuid;
    v_is_admin boolean;
BEGIN
    v_token := btrim(coalesce(token, ''));
    IF v_token = '' OR char_length(v_token) < 32 THEN
        RETURN jsonb_build_object('ok', false, 'error', 'invalid_session');
    END IF;

    v_token_hash := encode(digest(v_token, 'sha256'), 'hex');

    SELECT s.user_id, s.is_admin INTO v_user_id, v_is_admin
    FROM public.sessions s
    WHERE s.token_hash = v_token_hash
      AND s.expires_at > now();

    IF NOT FOUND OR coalesce(v_is_admin, false) OR v_user_id IS NULL THEN
        RETURN jsonb_build_object('ok', false, 'error', 'invalid_session');
    END IF;

    DELETE FROM public.users u WHERE u.id = v_user_id;

    RETURN jsonb_build_object('ok', true);
END;
$$;

-- 4g. admin_count_users(token) (admin-only)
CREATE OR REPLACE FUNCTION public.admin_count_users(
    token text
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
#variable_conflict use_column
DECLARE
    v_admin_phone text;
    v_total bigint;
BEGIN
    v_admin_phone := public._acct_require_admin_phone(token);
    IF v_admin_phone IS NULL THEN
        RETURN jsonb_build_object('ok', false, 'error', 'forbidden');
    END IF;

    SELECT count(*) INTO v_total
    FROM public.users u
    WHERE NOT EXISTS (
        SELECT 1 FROM public.admins a WHERE a.phone_e164 = u.phone_e164
    );

    RETURN jsonb_build_object('ok', true, 'total_users', v_total);
END;
$$;

-- 4h. admin_list_users(token, query, page, page_size, sort_by) (admin-only)
CREATE OR REPLACE FUNCTION public.admin_list_users(
    token text,
    query text DEFAULT '',
    page integer DEFAULT 1,
    page_size integer DEFAULT 20,
    sort_by text DEFAULT 'newest'
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
#variable_conflict use_column
DECLARE
    v_admin_phone text;
    v_trimmed text;
    v_digits text;
    v_date_like text;
    v_name_norm text;
    v_page integer;
    v_size integer;
    v_offset integer;
    v_sort text;
    v_total bigint;
    v_users jsonb;
BEGIN
    v_admin_phone := public._acct_require_admin_phone(token);
    IF v_admin_phone IS NULL THEN
        RETURN jsonb_build_object('ok', false, 'error', 'forbidden');
    END IF;

    v_trimmed := btrim(coalesce(query, ''));
    v_digits := regexp_replace(public._acct_normalize_digits(v_trimmed), '[^0-9]', '', 'g');
    v_date_like := public._acct_normalize_digits(v_trimmed);
    v_name_norm := public._acct_normalize_name(v_trimmed);
    v_page := greatest(coalesce(page, 1), 1);
    v_size := least(greatest(coalesce(page_size, 20), 1), 50);
    v_offset := (v_page - 1) * v_size;
    v_sort := CASE WHEN lower(coalesce(sort_by, 'newest')) = 'name' THEN 'name' ELSE 'newest' END;

    WITH filtered AS (
        SELECT u.*
        FROM public.users u
        WHERE NOT EXISTS (
            SELECT 1 FROM public.admins a WHERE a.phone_e164 = u.phone_e164
        )
        AND (
            v_trimmed = ''
            OR (v_digits <> '' AND replace(u.phone_e164, '+', '') LIKE '%' || v_digits || '%')
            OR (v_name_norm <> '' AND u.full_name_normalized LIKE '%' || v_name_norm || '%')
            OR (v_date_like <> '' AND to_char(u.birth_date, 'YYYY-MM-DD') LIKE '%' || v_date_like || '%')
        )
    ),
    counted AS (
        SELECT count(*) AS total_count FROM filtered
    ),
    paged AS (
        SELECT
            f.id,
            f.full_name,
            f.phone_e164,
            to_char(f.birth_date, 'YYYY-MM-DD') AS birth_date,
            f.created_at,
            f.last_seen_at,
            f.status,
            f.app_version
        FROM filtered f
        ORDER BY
            CASE WHEN v_sort = 'name' THEN f.full_name_normalized ELSE '' END ASC,
            f.created_at DESC
        LIMIT v_size OFFSET v_offset
    )
    SELECT
        c.total_count,
        coalesce((
            SELECT jsonb_agg(
                jsonb_build_object(
                    'id', p.id,
                    'full_name', p.full_name,
                    'phone_e164', p.phone_e164,
                    'birth_date', p.birth_date,
                    'created_at', p.created_at,
                    'last_seen_at', p.last_seen_at,
                    'status', p.status,
                    'app_version', p.app_version
                )
            )
            FROM paged p
        ), '[]'::jsonb)
    INTO v_total, v_users
    FROM counted c;

    RETURN jsonb_build_object(
        'ok', true,
        'total_count', v_total,
        'page', v_page,
        'page_size', v_size,
        'users', v_users
    );
END;
$$;

-- 5. Restrict RPC execution to anon & authenticated roles only
REVOKE ALL ON FUNCTION public.register_user(text, text, text, text) FROM PUBLIC;
REVOKE ALL ON FUNCTION public.sign_in(text, text, text, text) FROM PUBLIC;
REVOKE ALL ON FUNCTION public.admin_sign_in(text, text, text) FROM PUBLIC;
REVOKE ALL ON FUNCTION public.validate_session(text, text) FROM PUBLIC;
REVOKE ALL ON FUNCTION public.sign_out(text) FROM PUBLIC;
REVOKE ALL ON FUNCTION public.delete_account(text) FROM PUBLIC;
REVOKE ALL ON FUNCTION public.admin_count_users(text) FROM PUBLIC;
REVOKE ALL ON FUNCTION public.admin_list_users(text, text, integer, integer, text) FROM PUBLIC;

GRANT EXECUTE ON FUNCTION public.register_user(text, text, text, text) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.sign_in(text, text, text, text) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.admin_sign_in(text, text, text) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.validate_session(text, text) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.sign_out(text) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.delete_account(text) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.admin_count_users(text) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.admin_list_users(text, text, integer, integer, text) TO anon, authenticated;
