-- ============================================================================
-- Lucky Earning Platform - 004: Triggers, Real-Time, RPC Analytics & Seed Rules
-- ============================================================================
-- 1. Automatic profile creation from auth.users
-- 2. Counter sync triggers + real-time notification generation
-- 3. Safe RPC functions for views, shares, transparent reward estimation, & admin analytics
-- 4. Supabase Realtime publication setup
-- 5. Transparent default reward_rules configuration (NO fake user balances)
-- ============================================================================

-- 1. Sync new auth.users signups into public.users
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

    WHILE EXISTS (SELECT 1 FROM public.users WHERE username = candidate_username) LOOP
        suffix := suffix + 1;
        candidate_username := substr(base_username, 1, 24) || '_' || suffix::text;
    END LOOP;

    INSERT INTO public.users (id, username, full_name, preferred_language)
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

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
CREATE TRIGGER on_auth_user_created
    AFTER INSERT ON auth.users
    FOR EACH ROW
    EXECUTE FUNCTION public.handle_new_auth_user();

-- 2a. Likes counter & notification trigger
CREATE OR REPLACE FUNCTION public.handle_like_change()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_creator_id uuid;
    v_title text;
    v_actor_name text;
BEGIN
    PERFORM set_config('app.bypass_counter_guard', 'true', true);

    IF TG_OP = 'INSERT' THEN
        UPDATE public.videos
        SET likes_count = likes_count + 1
        WHERE id = NEW.video_id
        RETURNING creator_id, title INTO v_creator_id, v_title;

        IF v_creator_id IS NOT NULL AND v_creator_id <> NEW.user_id THEN
            SELECT username INTO v_actor_name FROM public.users WHERE id = NEW.user_id;
            INSERT INTO public.notifications (recipient_id, actor_id, type, video_id, title, body)
            VALUES (
                v_creator_id,
                NEW.user_id,
                'like',
                NEW.video_id,
                coalesce(v_actor_name, 'Someone') || ' liked your video',
                coalesce(v_title, '')
            );
        END IF;
        RETURN NEW;
    ELSIF TG_OP = 'DELETE' THEN
        UPDATE public.videos
        SET likes_count = GREATEST(0, likes_count - 1)
        WHERE id = OLD.video_id;
        RETURN OLD;
    END IF;
    RETURN NULL;
END;
$$;

DROP TRIGGER IF EXISTS trg_likes_after_change ON public.likes;
CREATE TRIGGER trg_likes_after_change
    AFTER INSERT OR DELETE ON public.likes
    FOR EACH ROW
    EXECUTE FUNCTION public.handle_like_change();

-- 2b. Comments counter & notification trigger
CREATE OR REPLACE FUNCTION public.handle_comment_change()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_creator_id uuid;
    v_actor_name text;
BEGIN
    PERFORM set_config('app.bypass_counter_guard', 'true', true);

    IF TG_OP = 'INSERT' THEN
        UPDATE public.videos
        SET comments_count = comments_count + 1
        WHERE id = NEW.video_id
        RETURNING creator_id INTO v_creator_id;

        IF v_creator_id IS NOT NULL AND v_creator_id <> NEW.user_id THEN
            SELECT username INTO v_actor_name FROM public.users WHERE id = NEW.user_id;
            INSERT INTO public.notifications (recipient_id, actor_id, type, video_id, title, body)
            VALUES (
                v_creator_id,
                NEW.user_id,
                'comment',
                NEW.video_id,
                coalesce(v_actor_name, 'Someone') || ' commented on your video',
                left(NEW.content, 120)
            );
        END IF;
        RETURN NEW;
    ELSIF TG_OP = 'DELETE' THEN
        UPDATE public.videos
        SET comments_count = GREATEST(0, comments_count - 1)
        WHERE id = OLD.video_id;
        RETURN OLD;
    END IF;
    RETURN NULL;
END;
$$;

DROP TRIGGER IF EXISTS trg_comments_after_change ON public.comments;
CREATE TRIGGER trg_comments_after_change
    AFTER INSERT OR DELETE ON public.comments
    FOR EACH ROW
    EXECUTE FUNCTION public.handle_comment_change();

-- 2c. Follows counter & notification trigger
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
        UPDATE public.users SET following_count = following_count + 1 WHERE id = NEW.follower_id;
        UPDATE public.users SET followers_count = followers_count + 1 WHERE id = NEW.following_id;

        SELECT username INTO v_actor_name FROM public.users WHERE id = NEW.follower_id;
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
        UPDATE public.users SET following_count = GREATEST(0, following_count - 1) WHERE id = OLD.follower_id;
        UPDATE public.users SET followers_count = GREATEST(0, followers_count - 1) WHERE id = OLD.following_id;
        RETURN OLD;
    END IF;
    RETURN NULL;
END;
$$;

DROP TRIGGER IF EXISTS trg_follows_after_change ON public.follows;
CREATE TRIGGER trg_follows_after_change
    AFTER INSERT OR DELETE ON public.follows
    FOR EACH ROW
    EXECUTE FUNCTION public.handle_follow_change();

-- 2d. Video moderation notification trigger
CREATE OR REPLACE FUNCTION public.handle_video_status_notification()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF NEW.status IS DISTINCT FROM OLD.status THEN
        IF NEW.status = 'approved' THEN
            INSERT INTO public.notifications (recipient_id, type, video_id, title, body)
            VALUES (
                NEW.creator_id,
                'video_approved',
                NEW.id,
                'Your video was approved!',
                NEW.title
            );
        ELSIF NEW.status = 'rejected' THEN
            INSERT INTO public.notifications (recipient_id, type, video_id, title, body)
            VALUES (
                NEW.creator_id,
                'video_rejected',
                NEW.id,
                'Video needs changes',
                coalesce(NEW.rejection_reason, NEW.title)
            );
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_video_status_notification ON public.videos;
CREATE TRIGGER trg_video_status_notification
    AFTER UPDATE ON public.videos
    FOR EACH ROW
    EXECUTE FUNCTION public.handle_video_status_notification();

-- 3. RPC Functions
CREATE OR REPLACE FUNCTION public.increment_video_view(p_video_id uuid, p_watch_seconds integer DEFAULT 0)
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    PERFORM set_config('app.bypass_counter_guard', 'true', true);
    UPDATE public.videos
    SET views_count = views_count + 1,
        watch_seconds_total = watch_seconds_total + GREATEST(0, least(p_watch_seconds, 3600))
    WHERE id = p_video_id
      AND status = 'approved';
END;
$$;

CREATE OR REPLACE FUNCTION public.increment_video_share(p_video_id uuid)
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    PERFORM set_config('app.bypass_counter_guard', 'true', true);
    UPDATE public.videos
    SET shares_count = shares_count + 1
    WHERE id = p_video_id
      AND status = 'approved';
END;
$$;

-- Transparent creator reward estimation computed purely from real analytics * active reward_rules
CREATE OR REPLACE FUNCTION public.get_creator_estimated_rewards(p_creator_id uuid)
RETURNS jsonb
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_views bigint := 0;
    v_likes bigint := 0;
    v_comments bigint := 0;
    v_shares bigint := 0;
    v_followers bigint := 0;
    v_breakdown jsonb := '[]'::jsonb;
    v_total_points numeric(14, 2) := 0;
    r record;
    v_metric numeric;
    v_raw_points numeric(14, 2);
    v_capped_points numeric(14, 2);
BEGIN
    IF auth.uid() IS DISTINCT FROM p_creator_id AND NOT public.is_admin() THEN
        RAISE EXCEPTION 'Unauthorized access to creator reward estimation.';
    END IF;

    SELECT
        coalesce(sum(views_count), 0),
        coalesce(sum(likes_count), 0),
        coalesce(sum(comments_count), 0),
        coalesce(sum(shares_count), 0)
    INTO v_views, v_likes, v_comments, v_shares
    FROM public.videos
    WHERE creator_id = p_creator_id AND status = 'approved';

    SELECT coalesce(followers_count, 0)
    INTO v_followers
    FROM public.users
    WHERE id = p_creator_id;

    FOR r IN
        SELECT * FROM public.reward_rules WHERE is_active = true ORDER BY created_at ASC
    LOOP
        v_metric := CASE r.unit_label
            WHEN '1000_views' THEN (v_views::numeric / 1000.0)
            WHEN 'like' THEN v_likes::numeric
            WHEN 'comment' THEN v_comments::numeric
            WHEN 'share' THEN v_shares::numeric
            WHEN 'follower' THEN v_followers::numeric
            ELSE 0
        END;
        v_raw_points := round(v_metric * r.points_per_unit, 2);
        v_capped_points := CASE
            WHEN r.max_points_cap IS NOT NULL THEN least(v_raw_points, r.max_points_cap)
            ELSE v_raw_points
        END;
        v_total_points := v_total_points + v_capped_points;

        v_breakdown := v_breakdown || jsonb_build_object(
            'rule_key', r.rule_key,
            'title_en', r.title_en,
            'title_hi', r.title_hi,
            'unit_label', r.unit_label,
            'points_per_unit', r.points_per_unit,
            'estimated_points', v_capped_points
        );
    END LOOP;

    RETURN jsonb_build_object(
        'creator_id', p_creator_id,
        'is_real_money', false,
        'withdrawals_enabled', false,
        'total_estimated_points', v_total_points,
        'metrics', jsonb_build_object(
            'approved_views', v_views,
            'approved_likes', v_likes,
            'approved_comments', v_comments,
            'approved_shares', v_shares,
            'followers', v_followers
        ),
        'breakdown', v_breakdown
    );
END;
$$;

-- Admin-only platform analytics RPC
CREATE OR REPLACE FUNCTION public.get_platform_analytics()
RETURNS jsonb
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF NOT public.is_admin() THEN
        RAISE EXCEPTION 'Only administrators can access platform analytics.';
    END IF;

    RETURN jsonb_build_object(
        'total_users', (SELECT count(*) FROM public.users),
        'suspended_users', (SELECT count(*) FROM public.users WHERE is_suspended = true),
        'total_videos', (SELECT count(*) FROM public.videos),
        'pending_videos', (SELECT count(*) FROM public.videos WHERE status = 'pending'),
        'approved_videos', (SELECT count(*) FROM public.videos WHERE status = 'approved'),
        'rejected_videos', (SELECT count(*) FROM public.videos WHERE status = 'rejected'),
        'open_reports', (SELECT count(*) FROM public.content_reports WHERE status = 'open'),
        'total_views', (SELECT coalesce(sum(views_count), 0) FROM public.videos),
        'total_likes', (SELECT coalesce(sum(likes_count), 0) FROM public.videos)
    );
END;
$$;

-- 4. Enable Supabase Realtime on notifications, comments, and videos
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_publication WHERE pubname = 'supabase_realtime') THEN
        BEGIN
            ALTER PUBLICATION supabase_realtime ADD TABLE public.notifications;
        EXCEPTION WHEN duplicate_object THEN NULL;
        END;
        BEGIN
            ALTER PUBLICATION supabase_realtime ADD TABLE public.comments;
        EXCEPTION WHEN duplicate_object THEN NULL;
        END;
        BEGIN
            ALTER PUBLICATION supabase_realtime ADD TABLE public.videos;
        EXCEPTION WHEN duplicate_object THEN NULL;
        END;
    END IF;
END;
$$;

-- 5. Default transparent reward estimation rules (system formula rules only, NO fake balances)
INSERT INTO public.reward_rules (
    rule_key, title_en, title_hi, description_en, description_hi,
    points_per_unit, unit_label, max_points_cap, is_active
)
VALUES
    (
        'approved_views_rate',
        'Verified Video Views',
        'सत्यापित वीडियो व्यूज़',
        'Estimated points per 1,000 approved video views. Prototype estimate only — not cash.',
        'प्रत्येक 1,000 स्वीकृत वीडियो व्यूज़ पर अनुमानित पॉइंट्स। केवल प्रोटोटाइप अनुमान — वास्तविक नकद नहीं।',
        10.0000, '1000_views', 50000.00, true
    ),
    (
        'engagement_likes_rate',
        'Audience Likes',
        'दर्शक लाइक्स',
        'Estimated points earned per like on approved videos.',
        'स्वीकृत वीडियो पर प्रत्येक लाइक के लिए अनुमानित पॉइंट्स।',
        0.2500, 'like', 25000.00, true
    ),
    (
        'community_comments_rate',
        'Meaningful Comments',
        'कमेंट्स सहभागिता',
        'Estimated points per comment received on approved videos.',
        'स्वीकृत वीडियो पर प्राप्त प्रत्येक कमेंट के लिए अनुमानित पॉइंट्स।',
        0.5000, 'comment', 25000.00, true
    ),
    (
        'creator_shares_rate',
        'Video Shares',
        'वीडियो शेयर',
        'Estimated points when viewers share your approved videos.',
        'दर्शकों द्वारा आपका स्वीकृत वीडियो शेयर करने पर अनुमानित पॉइंट्स।',
        1.0000, 'share', 25000.00, true
    ),
    (
        'follower_milestone_rate',
        'Creator Followers',
        'क्रिएटर फॉलोअर्स',
        'Estimated points per active follower on your creator profile.',
        'आपके क्रिएटर प्रोफ़ाइल पर प्रत्येक सक्रिय फॉलोअर के लिए अनुमानित पॉइंट्स।',
        2.0000, 'follower', 50000.00, true
    )
ON CONFLICT (rule_key) DO NOTHING;
