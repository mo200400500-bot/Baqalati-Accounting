-- Baqalati single-establishment / multi-user cloud foundation.
-- Apply in Supabase SQL Editor or with `supabase db push`.
create extension if not exists pgcrypto;

create table if not exists public.organizations (
  id uuid primary key default gen_random_uuid(),
  name text not null check (length(trim(name)) between 2 and 120),
  owner_user_id uuid not null references auth.users(id) on delete restrict,
  created_at timestamptz not null default now()
);

create table if not exists public.profiles (
  user_id uuid primary key references auth.users(id) on delete cascade,
  username text unique,
  display_name text not null default '',
  created_at timestamptz not null default now()
);

create table if not exists public.organization_members (
  organization_id uuid not null references public.organizations(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  role text not null check (role in ('OWNER','MANAGER','ACCOUNTANT','CASHIER','INVENTORY','VIEWER')),
  active boolean not null default true,
  permissions jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(),
  primary key (organization_id,user_id),
  -- Product scope: one establishment per login in this release.
  unique (user_id)
);

create table if not exists public.organization_devices (
  id uuid primary key default gen_random_uuid(),
  organization_id uuid not null references public.organizations(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  device_uuid uuid not null,
  device_name text not null default '',
  active boolean not null default true,
  last_seen_at timestamptz not null default now(),
  created_at timestamptz not null default now(),
  unique (organization_id,device_uuid)
);

-- Latest cloud snapshot per entity; event log below remains append-only.
create table if not exists public.sync_entities (
  organization_id uuid not null references public.organizations(id) on delete cascade,
  entity_table text not null check (entity_table in (
    'products','product_units','parties','invoices','invoice_items','stock_movements',
    'cash_entries','journal_entries','journal_vouchers','expenses','currencies',
    'cash_accounts','party_balances','annual_closings','annual_opening_balances'
  )),
  entity_uuid uuid not null,
  payload jsonb not null default '{}'::jsonb,
  version bigint not null default 1,
  deleted boolean not null default false,
  updated_by uuid not null references auth.users(id),
  updated_at timestamptz not null default now(),
  primary key (organization_id,entity_table,entity_uuid)
);

create table if not exists public.sync_events (
  id bigint generated always as identity primary key,
  organization_id uuid not null references public.organizations(id) on delete cascade,
  event_uuid uuid not null,
  entity_table text not null,
  entity_uuid uuid not null,
  operation text not null check (operation in ('INSERT','UPDATE','DELETE')),
  payload jsonb not null default '{}'::jsonb,
  entity_version bigint not null,
  device_uuid uuid not null,
  actor_user_id uuid not null references auth.users(id),
  created_at timestamptz not null default now(),
  unique (organization_id,event_uuid)
);
create index if not exists idx_sync_events_org_id on public.sync_events(organization_id,id);

create or replace function public.current_org_id()
returns uuid language sql stable security definer set search_path = public, auth
as $$ select organization_id from public.organization_members where user_id = auth.uid() and active limit 1 $$;

create or replace function public.current_member_role()
returns text language sql stable security definer set search_path = public, auth
as $$ select role from public.organization_members where user_id = auth.uid() and active limit 1 $$;

create or replace function public.create_organization(p_name text)
returns uuid language plpgsql security definer set search_path = public, auth
as $$
declare v_org uuid;
begin
  if auth.uid() is null then raise exception 'AUTH_REQUIRED'; end if;
  if exists(select 1 from public.organization_members where user_id=auth.uid()) then raise exception 'USER_ALREADY_HAS_ORGANIZATION'; end if;
  insert into public.organizations(name,owner_user_id) values(trim(p_name),auth.uid()) returning id into v_org;
  insert into public.organization_members(organization_id,user_id,role,permissions) values(v_org,auth.uid(),'OWNER','{"all":true}'::jsonb);
  insert into public.profiles(user_id) values(auth.uid()) on conflict(user_id) do nothing;
  return v_org;
end $$;

create or replace function public.register_device(p_device_uuid uuid,p_device_name text default '')
returns uuid language plpgsql security definer set search_path = public, auth
as $$
declare v_org uuid; v_id uuid;
begin
  v_org := public.current_org_id();
  if v_org is null then raise exception 'ACTIVE_MEMBERSHIP_REQUIRED'; end if;
  insert into public.organization_devices(organization_id,user_id,device_uuid,device_name,active,last_seen_at)
  values(v_org,auth.uid(),p_device_uuid,coalesce(p_device_name,''),true,now())
  on conflict(organization_id,device_uuid) do update set user_id=excluded.user_id,device_name=excluded.device_name,active=true,last_seen_at=now()
  returning id into v_id;
  return v_id;
end $$;

create or replace function public.push_sync_events(p_events jsonb)
returns jsonb language plpgsql security definer set search_path = public, auth
as $$
declare
  v_org uuid := public.current_org_id();
  e jsonb; v_uuid uuid; v_entity uuid; v_device uuid; v_table text; v_op text;
  v_payload jsonb; v_base bigint; v_current bigint; v_next bigint; v_count int := 0;
  v_conflicts jsonb := '[]'::jsonb; v_accepted jsonb := '[]'::jsonb;
begin
  if auth.uid() is null or v_org is null then raise exception 'ACTIVE_MEMBERSHIP_REQUIRED'; end if;
  if public.current_member_role() not in ('OWNER','MANAGER','ACCOUNTANT','CASHIER','INVENTORY') then raise exception 'ROLE_CANNOT_SYNC'; end if;
  if jsonb_typeof(p_events) <> 'array' or jsonb_array_length(p_events) > 200 then raise exception 'INVALID_BATCH'; end if;
  for e in select value from jsonb_array_elements(p_events) loop
    v_uuid := (e->>'event_uuid')::uuid;
    if exists(select 1 from public.sync_events where organization_id=v_org and event_uuid=v_uuid) then
      v_accepted := v_accepted || jsonb_build_array(v_uuid); continue;
    end if;
    v_table := e->>'entity_table'; v_entity := (e->>'entity_uuid')::uuid;
    v_op := e->>'operation'; v_device := (e->>'device_uuid')::uuid;
    v_payload := coalesce(e->'payload','{}'::jsonb); v_base := coalesce((e->>'base_version')::bigint,0);
    if v_table not in ('products','product_units','parties','invoices','invoice_items','stock_movements','cash_entries','journal_entries','journal_vouchers','expenses','currencies','cash_accounts','party_balances','annual_closings','annual_opening_balances') then raise exception 'ENTITY_NOT_ALLOWED'; end if;
    if v_op not in ('INSERT','UPDATE','DELETE') then raise exception 'OPERATION_NOT_ALLOWED'; end if;
    if not exists(select 1 from public.organization_devices d where d.organization_id=v_org and d.device_uuid=v_device and d.user_id=auth.uid() and d.active) then raise exception 'DEVICE_NOT_REGISTERED'; end if;
    select version into v_current from public.sync_entities where organization_id=v_org and entity_table=v_table and entity_uuid=v_entity for update;
    v_current := coalesce(v_current,0);
    if v_current <> v_base then
      v_conflicts := v_conflicts || jsonb_build_array(jsonb_build_object('event_uuid',v_uuid,'entity_table',v_table,'entity_uuid',v_entity,'expected_version',v_current,'base_version',v_base));
      continue;
    end if;
    v_next := v_current + 1;
    insert into public.sync_entities(organization_id,entity_table,entity_uuid,payload,version,deleted,updated_by,updated_at)
    values(v_org,v_table,v_entity,v_payload,v_next,v_op='DELETE',auth.uid(),now())
    on conflict(organization_id,entity_table,entity_uuid) do update set payload=excluded.payload,version=excluded.version,deleted=excluded.deleted,updated_by=excluded.updated_by,updated_at=now();
    insert into public.sync_events(organization_id,event_uuid,entity_table,entity_uuid,operation,payload,entity_version,device_uuid,actor_user_id)
    values(v_org,v_uuid,v_table,v_entity,v_op,v_payload,v_next,v_device,auth.uid());
    v_accepted := v_accepted || jsonb_build_array(v_uuid); v_count := v_count + 1;
  end loop;
  return jsonb_build_object('accepted',v_accepted,'conflicts',v_conflicts,'accepted_count',v_count);
end $$;

create or replace function public.pull_sync_events(p_after_id bigint default 0,p_limit int default 200)
returns jsonb language plpgsql security definer set search_path = public, auth
as $$
declare v_org uuid := public.current_org_id(); v_events jsonb; v_cursor bigint;
begin
  if auth.uid() is null or v_org is null then raise exception 'ACTIVE_MEMBERSHIP_REQUIRED'; end if;
  select coalesce(jsonb_agg(to_jsonb(x) order by x.id),'[]'::jsonb),coalesce(max(x.id),p_after_id)
    into v_events,v_cursor from (
      select id,event_uuid,entity_table,entity_uuid,operation,payload,entity_version,device_uuid,actor_user_id,created_at
      from public.sync_events where organization_id=v_org and id>greatest(p_after_id,0)
      order by id limit least(greatest(p_limit,1),500)
    ) x;
  return jsonb_build_object('events',v_events,'next_cursor',v_cursor);
end $$;

alter table public.organizations enable row level security;
alter table public.profiles enable row level security;
alter table public.organization_members enable row level security;
alter table public.organization_devices enable row level security;
alter table public.sync_entities enable row level security;
alter table public.sync_events enable row level security;

drop policy if exists members_read_own_org on public.organization_members;
create policy members_read_own_org on public.organization_members for select to authenticated using (organization_id=public.current_org_id());
drop policy if exists profiles_read_same_org on public.profiles;
create policy profiles_read_same_org on public.profiles for select to authenticated using (exists(select 1 from public.organization_members m where m.user_id=profiles.user_id and m.organization_id=public.current_org_id() and m.active));
drop policy if exists org_read_member on public.organizations;
create policy org_read_member on public.organizations for select to authenticated using (id=public.current_org_id());
drop policy if exists devices_read_org on public.organization_devices;
create policy devices_read_org on public.organization_devices for select to authenticated using (organization_id=public.current_org_id());
drop policy if exists entities_read_org on public.sync_entities;
create policy entities_read_org on public.sync_entities for select to authenticated using (organization_id=public.current_org_id());
drop policy if exists events_read_org on public.sync_events;
create policy events_read_org on public.sync_events for select to authenticated using (organization_id=public.current_org_id());

revoke all on function public.create_organization(text) from public;
revoke all on function public.register_device(uuid,text) from public;
revoke all on function public.push_sync_events(jsonb) from public;
revoke all on function public.pull_sync_events(bigint,int) from public;
grant execute on function public.create_organization(text) to authenticated;
grant execute on function public.register_device(uuid,text) to authenticated;
grant execute on function public.push_sync_events(jsonb) to authenticated;
grant execute on function public.pull_sync_events(bigint,int) to authenticated;
