-- ============================================================================
-- Lucky Earning Platform - 002: Row Level Security (RLS) & Access Guards
-- ============================================================================
-- Enforces strict zero-trust ownership and admin role checks on all tables.
-- ============================================================================

-- Helper function to check whether the current authenticated user is an active admin
CREATE OR REPLACE FUNCTION public.is_admin()
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.users
        WHERE id = auth.uid()
          AND role = 'admin'
          AND is_suspended = false
    );
$$;

-- Helper function to check whether current authenticated user is not suspended
CREATE OR REPLACE FUNCTION public.is_active_user()
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.users
        WHERE id = auth.uid()
          AND is_suspended = false
    );
$$;

-- Enable RLS across all tables
ALTER TABLE public.users ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.videos ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.likes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.comments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.follows ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reward_rules ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.content_reports ENABLE ROW LEVEL SECURITY;

-- ----------------------------------------------------------------------------
-- USERS POLICIES
-- ----------------------------------------------------------------------------
DROP POLICY IF EXISTS "Users are viewable by everyone when active or own or admin" ON public.users;
CREATE POLICY "Users are viewable by everyone when active or own or admin"
    ON public.users FOR SELECT
    USING (is_suspended = false OR auth.uid() = id OR public.is_admin());

DROP POLICY IF EXISTS "Users can insert their own profile" ON public.users;
CREATE POLICY "Users can insert their own profile"
    ON public.users FOR INSERT
    WITH CHECK (
        auth.uid() = id
        AND role = 'user'
        AND is_suspended = false
    );

DROP POLICY IF EXISTS "Users can update own profile or admin can update any" ON public.users;
CREATE POLICY "Users can update own profile or admin can update any"
    ON public.users FOR UPDATE
    USING (auth.uid() = id OR public.is_admin())
    WITH CHECK (auth.uid() = id OR public.is_admin());

-- Prevent non-admins from escalating role, unsuspending themselves, or tampering counters
CREATE OR REPLACE FUNCTION public.guard_user_sensitive_columns()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF NOT public.is_admin() THEN
        IF NEW.role IS DISTINCT FROM OLD.role THEN
            RAISE EXCEPTION 'Only administrators can change user roles.';
        END IF;
        IF NEW.is_suspended IS DISTINCT FROM OLD.is_suspended THEN
            RAISE EXCEPTION 'Only administrators can change suspension status.';
        END IF;
        IF current_setting('app.bypass_counter_guard', true) IS DISTINCT FROM 'true' THEN
            NEW.followers_count := OLD.followers_count;
            NEW.following_count := OLD.following_count;
        END IF;
    END IF;
    NEW.updated_at := now();
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_guard_user_sensitive_columns ON public.users;
CREATE TRIGGER trg_guard_user_sensitive_columns
    BEFORE UPDATE ON public.users
    FOR EACH ROW
    EXECUTE FUNCTION public.guard_user_sensitive_columns();

-- ----------------------------------------------------------------------------
-- VIDEOS POLICIES
-- ----------------------------------------------------------------------------
DROP POLICY IF EXISTS "Approved videos are public; owners and admins see all theirs" ON public.videos;
CREATE POLICY "Approved videos are public; owners and admins see all theirs"
    ON public.videos FOR SELECT
    USING (
        status = 'approved'
        OR auth.uid() = creator_id
        OR public.is_admin()
    );

DROP POLICY IF EXISTS "Authenticated active users can upload videos" ON public.videos;
CREATE POLICY "Authenticated active users can upload videos"
    ON public.videos FOR INSERT
    WITH CHECK (
        auth.uid() = creator_id
        AND public.is_active_user()
        AND status = 'pending'
    );

DROP POLICY IF EXISTS "Creators update own videos; admins update any" ON public.videos;
CREATE POLICY "Creators update own videos; admins update any"
    ON public.videos FOR UPDATE
    USING (auth.uid() = creator_id OR public.is_admin())
    WITH CHECK (auth.uid() = creator_id OR public.is_admin());

DROP POLICY IF EXISTS "Creators delete own videos; admins delete any" ON public.videos;
CREATE POLICY "Creators delete own videos; admins delete any"
    ON public.videos FOR DELETE
    USING (auth.uid() = creator_id OR public.is_admin());

-- Prevent creators from self-approving videos or modifying engagement counters
CREATE OR REPLACE FUNCTION public.guard_video_sensitive_columns()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF NOT public.is_admin() THEN
        IF NEW.status IS DISTINCT FROM OLD.status THEN
            RAISE EXCEPTION 'Only administrators can approve or reject videos.';
        END IF;
        IF NEW.rejection_reason IS DISTINCT FROM OLD.rejection_reason THEN
            RAISE EXCEPTION 'Only administrators can set rejection reasons.';
        END IF;
        IF current_setting('app.bypass_counter_guard', true) IS DISTINCT FROM 'true' THEN
            NEW.views_count := OLD.views_count;
            NEW.likes_count := OLD.likes_count;
            NEW.comments_count := OLD.comments_count;
            NEW.shares_count := OLD.shares_count;
            NEW.watch_seconds_total := OLD.watch_seconds_total;
        END IF;
    END IF;
    NEW.updated_at := now();
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_guard_video_sensitive_columns ON public.videos;
CREATE TRIGGER trg_guard_video_sensitive_columns
    BEFORE UPDATE ON public.videos
    FOR EACH ROW
    EXECUTE FUNCTION public.guard_video_sensitive_columns();

-- ----------------------------------------------------------------------------
-- LIKES POLICIES
-- ----------------------------------------------------------------------------
DROP POLICY IF EXISTS "Likes are readable on accessible videos" ON public.likes;
CREATE POLICY "Likes are readable on accessible videos"
    ON public.likes FOR SELECT
    USING (
        EXISTS (
            SELECT 1 FROM public.videos v
            WHERE v.id = video_id
              AND (v.status = 'approved' OR v.creator_id = auth.uid() OR public.is_admin())
        )
    );

DROP POLICY IF EXISTS "Users can like videos as themselves" ON public.likes;
CREATE POLICY "Users can like videos as themselves"
    ON public.likes FOR INSERT
    WITH CHECK (auth.uid() = user_id AND public.is_active_user());

DROP POLICY IF EXISTS "Users can remove their own likes" ON public.likes;
CREATE POLICY "Users can remove their own likes"
    ON public.likes FOR DELETE
    USING (auth.uid() = user_id OR public.is_admin());

-- ----------------------------------------------------------------------------
-- COMMENTS POLICIES
-- ----------------------------------------------------------------------------
DROP POLICY IF EXISTS "Comments are readable on accessible videos" ON public.comments;
CREATE POLICY "Comments are readable on accessible videos"
    ON public.comments FOR SELECT
    USING (
        EXISTS (
            SELECT 1 FROM public.videos v
            WHERE v.id = video_id
              AND (v.status = 'approved' OR v.creator_id = auth.uid() OR public.is_admin())
        )
    );

DROP POLICY IF EXISTS "Users can post comments as themselves" ON public.comments;
CREATE POLICY "Users can post comments as themselves"
    ON public.comments FOR INSERT
    WITH CHECK (auth.uid() = user_id AND public.is_active_user());

DROP POLICY IF EXISTS "Users can edit own comments" ON public.comments;
CREATE POLICY "Users can edit own comments"
    ON public.comments FOR UPDATE
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "Users can delete own comments or admin can delete" ON public.comments;
CREATE POLICY "Users can delete own comments or admin can delete"
    ON public.comments FOR DELETE
    USING (auth.uid() = user_id OR public.is_admin());

-- ----------------------------------------------------------------------------
-- FOLLOWS POLICIES
-- ----------------------------------------------------------------------------
DROP POLICY IF EXISTS "Follow relationships are publicly readable" ON public.follows;
CREATE POLICY "Follow relationships are publicly readable"
    ON public.follows FOR SELECT
    USING (true);

DROP POLICY IF EXISTS "Users can follow others as themselves" ON public.follows;
CREATE POLICY "Users can follow others as themselves"
    ON public.follows FOR INSERT
    WITH CHECK (auth.uid() = follower_id AND public.is_active_user());

DROP POLICY IF EXISTS "Users can unfollow as themselves" ON public.follows;
CREATE POLICY "Users can unfollow as themselves"
    ON public.follows FOR DELETE
    USING (auth.uid() = follower_id);

-- ----------------------------------------------------------------------------
-- NOTIFICATIONS POLICIES
-- ----------------------------------------------------------------------------
DROP POLICY IF EXISTS "Users can view only their own notifications" ON public.notifications;
CREATE POLICY "Users can view only their own notifications"
    ON public.notifications FOR SELECT
    USING (auth.uid() = recipient_id);

DROP POLICY IF EXISTS "Users can mark only their own notifications read" ON public.notifications;
CREATE POLICY "Users can mark only their own notifications read"
    ON public.notifications FOR UPDATE
    USING (auth.uid() = recipient_id)
    WITH CHECK (auth.uid() = recipient_id);

DROP POLICY IF EXISTS "Users can delete own notifications" ON public.notifications;
CREATE POLICY "Users can delete own notifications"
    ON public.notifications FOR DELETE
    USING (auth.uid() = recipient_id);

-- ----------------------------------------------------------------------------
-- REWARD RULES POLICIES (Transparent public read, Admin-only write)
-- ----------------------------------------------------------------------------
DROP POLICY IF EXISTS "Reward rules are transparently readable by everyone" ON public.reward_rules;
CREATE POLICY "Reward rules are transparently readable by everyone"
    ON public.reward_rules FOR SELECT
    USING (true);

DROP POLICY IF EXISTS "Only admins can insert reward rules" ON public.reward_rules;
CREATE POLICY "Only admins can insert reward rules"
    ON public.reward_rules FOR INSERT
    WITH CHECK (public.is_admin());

DROP POLICY IF EXISTS "Only admins can update reward rules" ON public.reward_rules;
CREATE POLICY "Only admins can update reward rules"
    ON public.reward_rules FOR UPDATE
    USING (public.is_admin())
    WITH CHECK (public.is_admin());

DROP POLICY IF EXISTS "Only admins can delete reward rules" ON public.reward_rules;
CREATE POLICY "Only admins can delete reward rules"
    ON public.reward_rules FOR DELETE
    USING (public.is_admin());

-- ----------------------------------------------------------------------------
-- CONTENT REPORTS POLICIES
-- ----------------------------------------------------------------------------
DROP POLICY IF EXISTS "Users can submit reports as themselves" ON public.content_reports;
CREATE POLICY "Users can submit reports as themselves"
    ON public.content_reports FOR INSERT
    WITH CHECK (auth.uid() = reporter_id AND public.is_active_user());

DROP POLICY IF EXISTS "Reporters see own reports; admins see all" ON public.content_reports;
CREATE POLICY "Reporters see own reports; admins see all"
    ON public.content_reports FOR SELECT
    USING (auth.uid() = reporter_id OR public.is_admin());

DROP POLICY IF EXISTS "Only admins can update report status" ON public.content_reports;
CREATE POLICY "Only admins can update report status"
    ON public.content_reports FOR UPDATE
    USING (public.is_admin())
    WITH CHECK (public.is_admin());
