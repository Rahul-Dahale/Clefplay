-- Clefplay backend for Supabase (free plan, no card needed).
-- Run this whole file once: Supabase dashboard > SQL Editor > New query > paste > Run.

-- 1. Tables ------------------------------------------------------------------
create table if not exists profiles (
  id uuid primary key references auth.users on delete cascade,
  email text, name text, is_admin boolean not null default false,
  created_at timestamptz default now());

create table if not exists songs (
  id uuid primary key default gen_random_uuid(),
  title text not null, artist text not null,
  album text default '', genre text default 'Other', language text default '', mood text default '',
  year int default 0, duration_ms bigint default 0,
  audio_url text not null, cover_url text default '',
  created_at timestamptz default now());

create table if not exists likes (
  user_id uuid references auth.users on delete cascade,
  song_id uuid references songs on delete cascade,
  created_at timestamptz default now(),
  primary key (user_id, song_id));

create table if not exists playlists (
  id uuid primary key default gen_random_uuid(),
  user_id uuid references auth.users on delete cascade,
  name text not null, created_at timestamptz default now());

create table if not exists playlist_songs (
  playlist_id uuid references playlists on delete cascade,
  song_id uuid references songs on delete cascade,
  position int default 0,
  primary key (playlist_id, song_id));

create table if not exists plays (
  id bigint generated always as identity primary key,
  user_id uuid references auth.users on delete cascade,
  song_id uuid references songs on delete cascade,
  played_at timestamptz default now());
create index if not exists plays_user_idx on plays (user_id, played_at desc);

-- "Continue listening": the last song and position, shared by every device of the same account
create table if not exists playback_state (
  user_id uuid primary key references auth.users on delete cascade,
  song_id uuid references songs on delete cascade,
  position_ms bigint default 0,
  updated_at timestamptz default now());

-- 2. New users get a profile automatically -----------------------------------
create or replace function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  insert into public.profiles (id, email, name)
  values (new.id, new.email, coalesce(new.raw_user_meta_data->>'name', split_part(new.email, '@', 1)));
  return new;
end; $$;
drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created after insert on auth.users
  for each row execute function public.handle_new_user();

-- 3. Admin check ---------------------------------------------------------------
create or replace function public.is_admin() returns boolean
language sql security definer set search_path = public stable as $$
  select coalesce((select is_admin from public.profiles where id = auth.uid()), false);
$$;

-- 4. Row level security: who can read and write what ---------------------------
alter table profiles enable row level security;
alter table songs enable row level security;
alter table likes enable row level security;
alter table playlists enable row level security;
alter table playlist_songs enable row level security;
alter table plays enable row level security;
alter table playback_state enable row level security;

drop policy if exists "own profile" on profiles;
create policy "own profile" on profiles for select to authenticated using (id = auth.uid());

drop policy if exists "songs read" on songs;
create policy "songs read" on songs for select to authenticated using (true);
drop policy if exists "songs admin write" on songs;
create policy "songs admin write" on songs for all to authenticated using (public.is_admin()) with check (public.is_admin());

drop policy if exists "own likes" on likes;
create policy "own likes" on likes for all to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());

drop policy if exists "own playlists" on playlists;
create policy "own playlists" on playlists for all to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());

drop policy if exists "own playlist songs" on playlist_songs;
create policy "own playlist songs" on playlist_songs for all to authenticated
  using (exists (select 1 from playlists p where p.id = playlist_id and p.user_id = auth.uid()))
  with check (exists (select 1 from playlists p where p.id = playlist_id and p.user_id = auth.uid()));

drop policy if exists "own plays" on plays;
create policy "own plays" on plays for all to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());

drop policy if exists "own state" on playback_state;
create policy "own state" on playback_state for all to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());

-- 5. File storage: music and cover images (public read, only the admin can upload) --
insert into storage.buckets (id, name, public) values ('music', 'music', true), ('covers', 'covers', true)
on conflict (id) do nothing;

drop policy if exists "admin uploads" on storage.objects;
create policy "admin uploads" on storage.objects for insert to authenticated
  with check (bucket_id in ('music', 'covers') and public.is_admin());
drop policy if exists "admin updates" on storage.objects;
create policy "admin updates" on storage.objects for update to authenticated
  using (bucket_id in ('music', 'covers') and public.is_admin());
drop policy if exists "admin deletes" on storage.objects;
create policy "admin deletes" on storage.objects for delete to authenticated
  using (bucket_id in ('music', 'covers') and public.is_admin());

-- 6. Make YOURSELF the admin. First sign up in the app, then run this with your email:
-- update profiles set is_admin = true where email = 'you@example.com';

-- 7. Sign in a TV or watch with a QR code ------------------------------------
-- The TV asks for a code and shows it as a QR code. The phone scans it and calls the
-- approve-pairing Edge Function (backend/supabase/functions). The TV then picks up a one-time token.
-- Nobody can read this table directly: only the functions below and the Edge Function touch it.
create table if not exists device_pairings (
  id uuid primary key default gen_random_uuid(),
  status text not null default 'pending',
  token_hash text,
  expires_at timestamptz not null default now() + interval '5 minutes');
alter table device_pairings enable row level security;

create or replace function public.create_pairing() returns uuid
language plpgsql security definer set search_path = public as $$
declare pid uuid;
begin
  delete from public.device_pairings where expires_at < now();
  insert into public.device_pairings default values returning id into pid;
  return pid;
end; $$;

create or replace function public.claim_pairing(p_id uuid) returns text
language plpgsql security definer set search_path = public as $$
declare t text;
begin
  select token_hash into t from public.device_pairings
   where id = p_id and status = 'approved' and expires_at > now();
  if t is not null then delete from public.device_pairings where id = p_id; end if;
  return t;   -- null until the phone has approved the code; the token is handed out only once
end; $$;

grant execute on function public.create_pairing() to anon, authenticated;
grant execute on function public.claim_pairing(uuid) to anon, authenticated;
