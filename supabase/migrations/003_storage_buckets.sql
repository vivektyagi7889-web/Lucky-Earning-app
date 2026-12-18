-- ============================================================================
-- Lucky Earning Platform - 003: Storage Buckets & Object Security Policies
-- ============================================================================
-- Creates storage buckets for user avatars, video thumbnails, and videos.
-- Users can upload, overwrite, and delete ONLY inside their own {uid}/ prefix.
-- ============================================================================

INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES
    (
        'avatars',
        'avatars',
        true,
        5242880, -- 5 MB
        ARRAY['image/jpeg', 'image/png', 'image/webp']
    ),
    (
        'thumbnails',
        'thumbnails',
        true,
        5242880, -- 5 MB
        ARRAY['image/jpeg', 'image/png', 'image/webp']
    ),
    (
        'videos',
        'videos',
        true,
        157286400, -- 150 MB
        ARRAY['video/mp4', 'video/webm', 'video/quicktime']
    )
ON CONFLICT (id) DO UPDATE SET
    public = EXCLUDED.public,
    file_size_limit = EXCLUDED.file_size_limit,
    allowed_mime_types = EXCLUDED.allowed_mime_types;

-- Public read access for published media buckets
DROP POLICY IF EXISTS "Public read access for Lucky Earning media" ON storage.objects;
CREATE POLICY "Public read access for Lucky Earning media"
    ON storage.objects FOR SELECT
    USING (bucket_id IN ('avatars', 'thumbnails', 'videos'));

-- Authenticated users can upload only into their own {auth.uid()}/ folder
DROP POLICY IF EXISTS "Users upload to their own folder only" ON storage.objects;
CREATE POLICY "Users upload to their own folder only"
    ON storage.objects FOR INSERT
    TO authenticated
    WITH CHECK (
        bucket_id IN ('avatars', 'thumbnails', 'videos')
        AND (storage.foldername(name))[1] = auth.uid()::text
        AND public.is_active_user()
    );

-- Users can update only files in their own {auth.uid()}/ folder
DROP POLICY IF EXISTS "Users update their own media files" ON storage.objects;
CREATE POLICY "Users update their own media files"
    ON storage.objects FOR UPDATE
    TO authenticated
    USING (
        bucket_id IN ('avatars', 'thumbnails', 'videos')
        AND (storage.foldername(name))[1] = auth.uid()::text
    )
    WITH CHECK (
        bucket_id IN ('avatars', 'thumbnails', 'videos')
        AND (storage.foldername(name))[1] = auth.uid()::text
    );

-- Users can delete their own files; admins can remove violating media
DROP POLICY IF EXISTS "Users delete own media or admins delete" ON storage.objects;
CREATE POLICY "Users delete own media or admins delete"
    ON storage.objects FOR DELETE
    TO authenticated
    USING (
        bucket_id IN ('avatars', 'thumbnails', 'videos')
        AND (
            (storage.foldername(name))[1] = auth.uid()::text
            OR public.is_admin()
        )
    );
