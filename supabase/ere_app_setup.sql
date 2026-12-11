-- 에레 중층외상센터 Android 앱용 DB 설정
-- 기존 홈페이지 테이블은 삭제/변경하지 않습니다.
create extension if not exists pgcrypto;
create schema if not exists app_private;

create table if not exists app_private.app_codes (
  id boolean primary key default true check (id),
  member_code_hash text not null,
  admin_code_hash text not null,
  admin_nickname text not null
);
revoke all on schema app_private from public, anon, authenticated;
revoke all on all tables in schema app_private from public, anon, authenticated;

insert into app_private.app_codes(id, member_code_hash, admin_code_hash, admin_nickname)
values (true, encode(digest('1101','sha256'),'hex'),
              encode(digest('3938','sha256'),'hex'),
              '앤써니킴')
on conflict (id) do update set
  member_code_hash = excluded.member_code_hash,
  admin_code_hash = excluded.admin_code_hash,
  admin_nickname = excluded.admin_nickname;

create table if not exists public.legion_app_members (
  id uuid primary key default gen_random_uuid(),
  nickname text not null unique,
  created_at timestamptz not null default now()
);

create table if not exists public.legion_app_schedules (
  id uuid primary key default gen_random_uuid(),
  kind text not null check (kind in ('abyss','raid')),
  title text not null check (char_length(trim(title)) between 1 and 80),
  day_of_week smallint null check (day_of_week between 1 and 7),
  event_time time not null,
  repeat_daily boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  check (
    (kind='abyss' and repeat_daily=true and day_of_week is null)
    or
    (kind='raid' and repeat_daily=false and day_of_week is not null)
  )
);

alter table public.legion_app_members enable row level security;
alter table public.legion_app_schedules enable row level security;
revoke all on public.legion_app_members from anon, authenticated;
revoke all on public.legion_app_schedules from anon, authenticated;
grant select on public.legion_app_schedules to anon, authenticated;

drop policy if exists legion_app_schedule_read on public.legion_app_schedules;
create policy legion_app_schedule_read on public.legion_app_schedules
for select to anon, authenticated using (true);

create or replace function public.legion_app_register(p_nickname text, p_invite_code text)
returns jsonb language plpgsql security definer set search_path = public, app_private, pg_temp as $$
declare ok boolean;
begin
  select encode(digest(p_invite_code,'sha256'),'hex') = member_code_hash
    into ok from app_private.app_codes where id=true;
  if not coalesce(ok,false) then raise exception '가입 코드가 올바르지 않습니다.'; end if;
  if char_length(trim(coalesce(p_nickname,''))) not between 1 and 20 then
    raise exception '닉네임은 1~20자로 입력해 주세요.';
  end if;
  if exists (select 1 from public.legion_app_members where nickname = trim(p_nickname)) then
    raise exception '이미 가입된 닉네임입니다.';
  end if;
  insert into public.legion_app_members(nickname) values(trim(p_nickname));
  return jsonb_build_object('ok',true,'nickname',trim(p_nickname));
end $$;

create or replace function public.legion_app_admin_login(p_nickname text, p_admin_code text)
returns boolean language plpgsql security definer set search_path = public, app_private, pg_temp as $$
declare ok boolean;
begin
  select (admin_nickname = trim(p_nickname))
     and (encode(digest(p_admin_code,'sha256'),'hex') = admin_code_hash)
    into ok from app_private.app_codes where id=true;
  return coalesce(ok,false);
end $$;

create or replace function public.legion_app_save_schedule(
  p_admin_code text, p_id uuid, p_kind text, p_title text,
  p_day_of_week smallint, p_event_time time, p_repeat_daily boolean
) returns uuid language plpgsql security definer set search_path = public, app_private, pg_temp as $$
declare ok boolean; saved_id uuid;
begin
  select encode(digest(p_admin_code,'sha256'),'hex') = admin_code_hash
    into ok from app_private.app_codes where id=true;
  if not coalesce(ok,false) then raise exception '관리자 인증에 실패했습니다.'; end if;
  if p_kind not in ('abyss','raid') then raise exception '잘못된 일정 종류입니다.'; end if;
  if char_length(trim(coalesce(p_title,''))) not between 1 and 80 then raise exception '이름을 입력해 주세요.'; end if;
  if p_kind='abyss' and (p_day_of_week is not null or p_repeat_daily is not true) then raise exception '어비스 보스는 매일 반복 일정이어야 합니다.'; end if;
  if p_kind='raid' and (p_day_of_week is null or p_repeat_daily is not false) then raise exception '레이드는 요일을 지정해야 합니다.'; end if;
  if p_id is null then
    insert into public.legion_app_schedules(kind,title,day_of_week,event_time,repeat_daily)
    values(p_kind,trim(p_title),p_day_of_week,p_event_time,p_repeat_daily) returning id into saved_id;
  else
    update public.legion_app_schedules set kind=p_kind,title=trim(p_title),
      day_of_week=p_day_of_week,event_time=p_event_time,repeat_daily=p_repeat_daily,
      updated_at=now() where id=p_id returning id into saved_id;
    if saved_id is null then raise exception '수정할 일정을 찾을 수 없습니다.'; end if;
  end if;
  return saved_id;
end $$;

create or replace function public.legion_app_delete_schedule(p_admin_code text, p_id uuid)
returns boolean language plpgsql security definer set search_path = public, app_private, pg_temp as $$
declare ok boolean;
begin
  select encode(digest(p_admin_code,'sha256'),'hex') = admin_code_hash
    into ok from app_private.app_codes where id=true;
  if not coalesce(ok,false) then raise exception '관리자 인증에 실패했습니다.'; end if;
  delete from public.legion_app_schedules where id=p_id;
  return true;
end $$;

revoke all on function public.legion_app_register(text,text) from public;
revoke all on function public.legion_app_admin_login(text,text) from public;
revoke all on function public.legion_app_save_schedule(text,uuid,text,text,smallint,time,boolean) from public;
revoke all on function public.legion_app_delete_schedule(text,uuid) from public;
grant execute on function public.legion_app_register(text,text) to anon, authenticated;
grant execute on function public.legion_app_admin_login(text,text) to anon, authenticated;
grant execute on function public.legion_app_save_schedule(text,uuid,text,text,smallint,time,boolean) to anon, authenticated;
grant execute on function public.legion_app_delete_schedule(text,uuid) to anon, authenticated;

-- 어비스 보스 4개 고정 출현 시간 슬롯
create unique index if not exists legion_app_one_abyss_slot_per_time
on public.legion_app_schedules(event_time) where kind='abyss';

insert into public.legion_app_schedules(kind,title,day_of_week,event_time,repeat_daily)
values
 ('abyss','보스 이름 입력 필요',null,'09:00',true),
 ('abyss','보스 이름 입력 필요',null,'13:00',true),
 ('abyss','보스 이름 입력 필요',null,'21:00',true),
 ('abyss','보스 이름 입력 필요',null,'01:00',true)
on conflict do nothing;
