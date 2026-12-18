-- ============================================================================
-- Lucky Earning Platform - 005: Dedicated `profiles` Table & Strict Owner RLS
-- ============================================================================
-- Stores authenticated user profile data in `public.profiles` with strict
-- owner-only Row Level Security (each user can only access their own row),
-- while keeping `public.users` synced for public video creator attribution.
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.profiles (
    id uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    username text NOT NULL UNIQUE,
    full_name text NOT NULL DEFAULT '',
    bio text NOT NULL DEFAULT '',
    avatar_url text,
    role text NOT NULL DEFAULT 'user' CHECK (role IN ('user', 'creator', 'admin')),
    preferred_language text NOT NULL DEFAULT 'en' CHECK (preferred_language IN ('en', 'hi')),
    is_suspended boolean NOT NULL DEFAULT false,
    followers_count bigint NOT NULL DEFAULT 0 CHECK (followers_count >= 0),
    following_count bigint NOT NULL DEFAULT 0 CHECK (following_count >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT profiles_username_format CHECK (char_length(username) BETWEEN 3 AND 32 AND username ~ '^[a-zA-Z0-9_]+$')
);

CREATE INDEX IF NOT EXISTS idx_profiles_username ON public.profiles (username);

-- Backfill existing users into `public.profiles`
INSERT INTO public.profiles (
    id, username, full_name, bio, avatar_url, role,
    preferred_language, is_suspended, followers_count, following_count,
    created_at, updated_at
)
SELECT
    id, username, full_name, bio, avatar_url, role,
    preferred_language, is_suspended, followers_count, following_count,
    created_at, updated_at
FROM public.users
ON CONFLICT (id) DO NOTHING;

-- Enable Row Level Security on `profiles`
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;

-- Strict owner-only RLS policies: each user accesses only their own profile row
DROP POLICY IF EXISTS "Users can view only their own profile row" ON public.profiles;
CREATE POLICY "Users can view only their own profile row"
    ON public.profiles FOR SELECT
    USING (auth.uid() = id OR public.is_admin());

DROP POLICY IF EXISTS "Users can insert only their own profile row" ON public.profiles;
CREATE POLICY "Users can insert only their own profile row"
    ON public.profiles FOR INSERT
    WITH CHECK (
        auth.uid() = id
        AND role = 'user'
        AND is_suspended = false
    );

DROP POLICY IF EXISTS "Users can update only their own profile row" ON public.profiles;
CREATE POLICY "Users can update only their own profile row"
    ON public.profiles FOR UPDATE
    USING (auth.uid() = id OR public.is_admin())
    WITH CHECK (auth.uid() = id OR public.is_admin());

DROP POLICY IF EXISTS "Users can delete only their own profile row" ON public.profiles;
CREATE POLICY "Users can delete only their own profile row"
    ON public.profiles FOR DELETE
    USING (auth.uid() = id OR public.is_admin());

-- Prevent non-admins from escalating roles or altering protected counters
DROP TRIGGER IF EXISTS trg_guard_profiles_sensitive_columns ON public.profiles;
CREATE TRIGGER trg_guard_profiles_sensitive_columns
    BEFORE UPDATE ON public.profiles
    FOR EACH ROW
    EXECUTE FUNCTION public.guard_user_sensitive_columns();

-- Sync changes from `public.profiles` -> `public.users` so video/comment joins stay intact
CREATE OR REPLACE FUNCTION public.sync_profile_to_public_users()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    PERFORM set_config('app.bypass_counter_guard', 'true', true);
    INSERT INTO public.users (
        id, username, full_name, bio, avatar_url, role,
        preferred_language, is_suspended, followers_count, following_count,
        created_at, updated_at
    )
    VALUES (
        NEW.id, NEW.username, NEW.full_name, NEW.bio, NEW.avatar_url, NEW.role,
        NEW.preferred_language, NEW.is_suspended, NEW.followers_count, NEW.following_count,
        NEW.created_at, NEW.updated_at
    )
    ON CONFLICT (id) DO UPDATE SET
        username = EXCLUDED.username,
        full_name = EXCLUDED.full_name,
        bio = EXCLUDED.bio,
        avatar_url = EXCLUDED.avatar_url,
        role = EXCLUDED.role,
        preferred_language = EXCLUDED.preferred_language,
        is_suspended = EXCLUDED.is_suspended,
        followers_count = EXCLUDED.followers_count,
        following_count = EXCLUDED.following_count,
        updated_at = EXCLUDED.updated_at;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_sync_profile_to_public_users ON public.profiles;
CREATE TRIGGER trg_sync_profile_to_public_users
    AFTER INSERT OR UPDATE ON public.profiles
    FOR EACH ROW
    EXECUTE FUNCTION public.sync_profile_to_public_users();

-- Update auth signup trigger to populate `public.profiles` (which auto-syncs `public.users`)
CREATE OR REPLACE FUNCTION public.handle_new_auth_user()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    base_username text;
    candidate_username text;
    suffix integer := 0;
BEGIN
    base_username := regexp_replace(
        lower(coalesce(NEW.raw_user_meta_data->>'username', split_part(NEW.email, '@', 1), 'creator')),
        '[^a-z0-9_]',
        '_',
        'g'
    );
    IF char_length(base_username) < 3 THEN
        base_username := 'creator_' || substr(replace(NEW.id::text, '-', ''), 1, 6);
    END IF;
    base_username := substr(base_username, 1, 24);
    candidate_username := base_username;

    WHILE EXISTS (SELECT 1 FROM public.profiles WHERE username = candidate_username) LOOP
        suffix := suffix + 1;
        candidate_username := substr(base_username, 1, 24) || '_' || suffix::text;
    END LOOP;

    INSERT INTO public.profiles (id, username, full_name, preferred_language)
    VALUES (
        NEW.id,
        candidate_username,
        coalesce(NEW.raw_user_meta_data->>'full_name', ''),
        CASE WHEN (NEW.raw_user_meta_data->>'preferred_language') = 'hi' THEN 'hi' ELSE 'en' END
    )
    ON CONFLICT (id) DO NOTHING;

    RETURN NEW;
END;
$$;

-- Update follow counter trigger so `public.profiles` and `public.users` stay aligned
CREATE OR REPLACE FUNCTION public.handle_follow_change()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_actor_name text;
BEGIN
    PERFORM set_config('app.bypass_counter_guard', 'true', true);

    IF TG_OP = 'INSERT' THEN
        UPDATE public.profiles SET following_count = following_count + 1 WHERE id = NEW.follower_id;
        UPDATE public.profiles SET followers_count = followers_count + 1 WHERE id = NEW.following_id;

        SELECT username INTO v_actor_name FROM public.profiles WHERE id = NEW.follower_id;
        INSERT INTO public.notifications (recipient_id, actor_id, type, title, body)
        VALUES (
            NEW.following_id,
            NEW.follower_id,
            'follow',
            coalesce(v_actor_name, 'Someone') || ' started following you',
            ''
        );
        RETURN NEW;
    ELSIF TG_OP = 'DELETE' THEN
        UPDATE public.profiles SET following_count = GREATEST(0, following_count - 1) WHERE id = OLD.follower_id;
        UPDATE public.profiles SET followers_count = GREATEST(0, followers_count - 1) WHERE id = OLD.following_id;
        RETURN OLD;
    END IF;
    RETURN NULL;
END;
$$;
