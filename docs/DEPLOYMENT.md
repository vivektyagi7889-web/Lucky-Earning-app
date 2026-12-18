# Lucky Earning — Deployment & Setup Guide

## 1. Supabase Database & Storage Setup
1. Create a new project at [supabase.com](https://supabase.com).
2. Open the **SQL Editor** in your Supabase Dashboard and execute the migration scripts in order:
   - `supabase/migrations/001_initial_schema.sql`
   - `supabase/migrations/002_rls_policies.sql`
   - `supabase/migrations/003_storage_buckets.sql`
   - `supabase/migrations/004_realtime_and_triggers.sql`
   - `supabase/migrations/005_profiles_table_and_strict_rls.sql`
3. In **Authentication -> Providers**, ensure Email/Password sign-up is enabled.
4. To promote your first Administrator account after signing up in the app or website:
   ```sql
   UPDATE public.profiles
   SET role = 'admin'
   WHERE id = '<YOUR_AUTH_USER_UUID>';
   ```

## 2. Android App Setup (AI Studio)
1. Open the **Secrets** panel in AI Studio (or `.env` locally — never commit `.env`).
2. Add your Supabase project credentials:
   - `SUPABASE_URL=https://YOUR_PROJECT_REF.supabase.co`
   - `SUPABASE_ANON_KEY=YOUR_SUPABASE_ANON_KEY`
3. Never place your `service_role` key in `.env`, `BuildConfig`, or client code.
4. Build and run via Android Studio / AI Studio preview, or export an APK/AAB via the Settings menu.

## 3. Progressive Web App (PWA) & Google Cloud Run Deployment (`/web/`)
1. **Local preview**: Copy `/web/config.example.js` to `/web/config.js` (gitignored) and run `node web/server.mjs`.
2. **Deploy to Google Cloud Run** (never pass `GEMINI_API_KEY` or `SUPABASE_SERVICE_ROLE_KEY` to the frontend container):
   ```bash
   gcloud run deploy lucky-earning-pwa \
     --source ./web \
     --region asia-south1 \
     --allow-unauthenticated \
     --set-env-vars "SUPABASE_URL=https://jprngyqpfbcflicxfqxn.supabase.co,SUPABASE_ANON_KEY=YOUR_SUPABASE_PUBLISHABLE_OR_ANON_KEY"
   ```
3. The Cloud Run container (`web/Dockerfile` + `web/server.mjs`) serves `/manifest.webmanifest`, `/sw.js`, `/icons/*`, and `/config.js` dynamically from `SUPABASE_URL` and `SUPABASE_ANON_KEY` while blocking access to non-public files and keeping any server secrets isolated.
4. On Android Chrome, opening the deployed HTTPS Cloud Run URL displays the **Install App** button (`beforeinstallprompt`) to install **Lucky Earning** with its custom icon and splash screen.

## 4. Prototype Boundaries & Unfinished Features
- **Estimated Creator Rewards Only**: Calculated strictly from verified `videos` analytics and `reward_rules`.
- **Disabled by Design in Prototype**: Real-money balances, payout requests, withdrawals, bank/UPI account linking, and KYC identity collection are intentionally disabled.
- **Unfinished / Future Production Work**: Server-side payment gateway integration, automated AI video transcoding/HLS adaptive bitrate streaming, and push notifications via FCM.
