-- ============================================================================
-- Lucky Earning Platform - 001: Initial Database Schema
-- ============================================================================
-- Creates core tables for users, videos, likes, comments, follows,
-- notifications, content_reports, and transparent reward_rules.
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- 1. Users table (mirrors auth.users with role, language, and profile metadata)
CREATE TABLE IF NOT EXISTS public.users (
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
    CONSTRAINT username_format CHECK (char_length(username) BETWEEN 3 AND 32 AND username ~ '^[a-zA-Z0-9_]+$')
);

CREATE INDEX IF NOT EXISTS idx_users_username ON public.users (username);
CREATE INDEX IF NOT EXISTS idx_users_role ON public.users (role);

-- 2. Videos table (supports short Reels/Shorts and long-form videos)
CREATE TABLE IF NOT EXISTS public.videos (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    creator_id uuid NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    title text NOT NULL CHECK (char_length(trim(title)) BETWEEN 1 AND 150),
    description text NOT NULL DEFAULT '' CHECK (char_length(description) <= 2000),
    video_type text NOT NULL CHECK (video_type IN ('short', 'long')),
    video_url text NOT NULL,
    thumbnail_url text,
    duration_seconds integer NOT NULL DEFAULT 0 CHECK (duration_seconds >= 0),
    tags text[] NOT NULL DEFAULT '{}',
    language text NOT NULL DEFAULT 'en' CHECK (language IN ('en', 'hi')),
    status text NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'approved', 'rejected')),
    rejection_reason text,
    views_count bigint NOT NULL DEFAULT 0 CHECK (views_count >= 0),
    likes_count bigint NOT NULL DEFAULT 0 CHECK (likes_count >= 0),
    comments_count bigint NOT NULL DEFAULT 0 CHECK (comments_count >= 0),
    shares_count bigint NOT NULL DEFAULT 0 CHECK (shares_count >= 0),
    watch_seconds_total bigint NOT NULL DEFAULT 0 CHECK (watch_seconds_total >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_videos_creator_id ON public.videos (creator_id);
CREATE INDEX IF NOT EXISTS idx_videos_status_type_created ON public.videos (status, video_type, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_videos_created_at ON public.videos (created_at DESC);

-- 3. Likes table
CREATE TABLE IF NOT EXISTS public.likes (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    video_id uuid NOT NULL REFERENCES public.videos(id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT unique_user_video_like UNIQUE (user_id, video_id)
);

CREATE INDEX IF NOT EXISTS idx_likes_video_id ON public.likes (video_id);
CREATE INDEX IF NOT EXISTS idx_likes_user_id ON public.likes (user_id);

-- 4. Comments table
CREATE TABLE IF NOT EXISTS public.comments (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    video_id uuid NOT NULL REFERENCES public.videos(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    content text NOT NULL CHECK (char_length(trim(content)) BETWEEN 1 AND 1000),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_comments_video_created ON public.comments (video_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_comments_user_id ON public.comments (user_id);

-- 5. Follows table
CREATE TABLE IF NOT EXISTS public.follows (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    follower_id uuid NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    following_id uuid NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT unique_follow_pair UNIQUE (follower_id, following_id),
    CONSTRAINT no_self_follow CHECK (follower_id <> following_id)
);

CREATE INDEX IF NOT EXISTS idx_follows_follower ON public.follows (follower_id);
CREATE INDEX IF NOT EXISTS idx_follows_following ON public.follows (following_id);

-- 6. Notifications table (Real-time enabled in migration 004)
CREATE TABLE IF NOT EXISTS public.notifications (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    recipient_id uuid NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    actor_id uuid REFERENCES public.users(id) ON DELETE SET NULL,
    type text NOT NULL CHECK (type IN ('like', 'comment', 'follow', 'video_approved', 'video_rejected', 'system')),
    video_id uuid REFERENCES public.videos(id) ON DELETE CASCADE,
    title text NOT NULL,
    body text NOT NULL DEFAULT '',
    is_read boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_notifications_recipient_created ON public.notifications (recipient_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_unread ON public.notifications (recipient_id, is_read) WHERE is_read = false;

-- 7. Reward Rules table (Transparent creator reward estimation formula only — no real money/payouts)
CREATE TABLE IF NOT EXISTS public.reward_rules (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    rule_key text NOT NULL UNIQUE,
    title_en text NOT NULL,
    title_hi text NOT NULL,
    description_en text NOT NULL,
    description_hi text NOT NULL,
    points_per_unit numeric(10, 4) NOT NULL DEFAULT 0 CHECK (points_per_unit >= 0),
    unit_label text NOT NULL CHECK (unit_label IN ('1000_views', 'like', 'comment', 'share', 'follower')),
    max_points_cap numeric(12, 2) CHECK (max_points_cap IS NULL OR max_points_cap >= 0),
    is_active boolean NOT NULL DEFAULT true,
    updated_by uuid REFERENCES public.users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

-- 8. Content Reports table (For community reporting & admin moderation)
CREATE TABLE IF NOT EXISTS public.content_reports (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_id uuid NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    video_id uuid NOT NULL REFERENCES public.videos(id) ON DELETE CASCADE,
    reason text NOT NULL CHECK (char_length(trim(reason)) BETWEEN 3 AND 100),
    details text NOT NULL DEFAULT '' CHECK (char_length(details) <= 1000),
    status text NOT NULL DEFAULT 'open' CHECK (status IN ('open', 'reviewed', 'dismissed', 'action_taken')),
    reviewed_by uuid REFERENCES public.users(id) ON DELETE SET NULL,
    reviewed_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_reports_status_created ON public.content_reports (status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_reports_video_id ON public.content_reports (video_id);
