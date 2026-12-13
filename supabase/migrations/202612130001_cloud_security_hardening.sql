-- Baqalati cloud security hardening.
-- Apply AFTER 202612120001_baqalati_cloud_foundation.sql.
-- This migration does not enable Android sync; it hardens the server RPC layer.

create table if not exists public.organization_audit_log (
  id bigint generated always as identity primary key,
  organization_id uuid not null references public.organizations(id) on delete cascade,
  actor_user_id uuid references auth.users(id) on delete set null,
  target_user_id uuid references auth.users(id) on delete set null,
  action text not null check (action in ('DEVICE_REGISTERED','MEMBER_ROLE_CHANGED','MEMBER_SUSPENDED','MEMBER_REACTIVATED')),
  details jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);
create index if not exists idx_org_audit_log_org_id
  on public.organization_audit_log(organization_id,id);

alter table public.organization_audit_log enable row level security;
drop policy if exists audit_read_owner_manager on public.organization_audit_log;
create policy audit_read_owner_manager
  on public.organization_audit_log for select to authenticated
  using (
    organization_id = public.current_org_id()
    and public.current_member_role() in ('OWNER','MANAGER')
  );

-- A member cannot read the raw event log directly. pull_sync_events is the
-- authenticated, bounded read path and remains SECURITY DEFINER.
revoke all on table public.sync_events from anon, authenticated;
revoke all on table public.organization_audit_log from anon, authenticated;
grant select on table public.organization_audit_log to authenticated;

create or replace function public.can_sync_entity(p_table text, p_operation text)
returns boolean
language plpgsql
stable
security definer
set search_path = public, auth, pg_temp
as $$
declare
  v_role text;
  v_permissions jsonb;
  v_override jsonb;
begin
  select role, permissions
    into v_role, v_permissions
  from public.organization_members
  where user_id = auth.uid()
    and organization_id = public.current_org_id()
    and active;

  if v_role is null then return false; end if;
  if v_role in ('OWNER','MANAGER') then return true; end if;

  v_override := coalesce(v_permissions -> p_table, '{}'::jsonb);
  if jsonb_typeof(v_override) = 'object'
     and v_override ? 'write' then
    return (v_override -> 'write') = 'true'::jsonb;
  end if;

  if v_role = 'ACCOUNTANT' then
    return p_table in (
      'parties','invoices','invoice_items','stock_movements',
      'cash_entries','journal_entries','journal_vouchers','expenses',
      'party_balances','annual_closings','annual_opening_balances'
    );
  elsif v_role = 'CASHIER' then
    return p_table in (
      'parties','invoices','invoice_items','stock_movements',
      'cash_entries','party_balances'
    );
  elsif v_role = 'INVENTORY' then
    return p_table in ('products','product_units','stock_movements');
  end if;

  return false;
end;
$$;

create or replace function public.register_device(p_device_uuid uuid,p_device_name text default '')
returns uuid
language plpgsql
security definer
set search_path = public, auth, pg_temp
as $$
declare
  v_org uuid;
  v_id uuid;
  v_owner uuid;
begin
  if auth.uid() is null or p_device_uuid is null then
    raise exception 'AUTH_REQUIRED_OR_INVALID_DEVICE';
  end if;

  v_org := public.current_org_id();
  if v_org is null then raise exception 'ACTIVE_MEMBERSHIP_REQUIRED'; end if;

  select user_id into v_owner
  from public.organization_devices
  where organization_id = v_org and device_uuid = p_device_uuid
  for update;

  if v_owner is not null and v_owner <> auth.uid() then
    raise exception 'DEVICE_ALREADY_BOUND_TO_ANOTHER_USER';
  end if;

  insert into public.organization_devices(
    organization_id,user_id,device_uuid,device_name,active,last_seen_at
  )
  values(v_org,auth.uid(),p_device_uuid,left(coalesce(p_device_name,''),120),true,now())
  on conflict(organization_id,device_uuid) do update
    set device_name = excluded.device_name,
        active = true,
        last_seen_at = now()
    where public.organization_devices.user_id = auth.uid()
  returning id into v_id;

  if v_id is null then raise exception 'DEVICE_REGISTRATION_REJECTED'; end if;

  insert into public.organization_audit_log(
    organization_id,actor_user_id,target_user_id,action,details
  ) values (
    v_org,auth.uid(),auth.uid(),'DEVICE_REGISTERED',
    jsonb_build_object('device_uuid',p_device_uuid,'device_name',left(coalesce(p_device_name,''),120))
  );

  return v_id;
end;
$$;

create or replace function public.push_sync_events(p_events jsonb)
returns jsonb
language plpgsql
security definer
set search_path = public, auth, pg_temp
as $$
declare
  v_org uuid := public.current_org_id();
  e jsonb;
  v_uuid uuid;
  v_entity uuid;
  v_device uuid;
  v_table text;
  v_op text;
  v_payload jsonb;
  v_base bigint;
  v_current bigint;
  v_next bigint;
  v_count int := 0;
  v_conflicts jsonb := '[]'::jsonb;
  v_accepted jsonb := '[]'::jsonb;
begin
  if auth.uid() is null or v_org is null then
    raise exception 'ACTIVE_MEMBERSHIP_REQUIRED';
  end if;

  if jsonb_typeof(p_events) is distinct from 'array'
     or jsonb_array_length(p_events) > 200 then
    raise exception 'INVALID_BATCH';
  end if;

  for e in select value from jsonb_array_elements(p_events) loop
    begin
      v_uuid := (e->>'event_uuid')::uuid;
      v_entity := (e->>'entity_uuid')::uuid;
      v_device := (e->>'device_uuid')::uuid;
      v_table := e->>'entity_table';
      v_op := upper(e->>'operation');
      v_payload := coalesce(e->'payload','{}'::jsonb);
      v_base := coalesce((e->>'base_version')::bigint,0);
    exception when others then
      raise exception 'INVALID_EVENT_FORMAT';
    end;

    if v_uuid is null or v_entity is null or v_device is null
       or v_base < 0 or jsonb_typeof(v_payload) is distinct from 'object' then
      raise exception 'INVALID_EVENT_FORMAT';
    end if;
    if octet_length(v_payload::text) > 262144 then
      raise exception 'EVENT_PAYLOAD_TOO_LARGE';
    end if;

    if v_table is null or v_table not in (
      'products','product_units','parties','invoices','invoice_items',
      'stock_movements','cash_entries','journal_entries','journal_vouchers',
      'expenses','currencies','cash_accounts','party_balances',
      'annual_closings','annual_opening_balances'
    ) then raise exception 'ENTITY_NOT_ALLOWED'; end if;

    if v_op is null or v_op not in ('INSERT','UPDATE','DELETE') then
      raise exception 'OPERATION_NOT_ALLOWED';
    end if;

    if not public.can_sync_entity(v_table,v_op) then
      raise exception 'ENTITY_PERMISSION_DENIED';
    end if;

    if not exists(
      select 1 from public.organization_devices d
      where d.organization_id=v_org
        and d.device_uuid=v_device
        and d.user_id=auth.uid()
        and d.active
    ) then raise exception 'DEVICE_NOT_REGISTERED'; end if;

    -- Serialize duplicate-event and same-entity writes, including first inserts
    -- where SELECT ... FOR UPDATE cannot lock a row that does not exist yet.
    perform pg_advisory_xact_lock(hashtextextended(v_org::text || ':event:' || v_uuid::text,0));
    if exists(
      select 1 from public.sync_events
      where organization_id=v_org and event_uuid=v_uuid
    ) then
      v_accepted := v_accepted || jsonb_build_array(v_uuid);
      continue;
    end if;

    perform pg_advisory_xact_lock(hashtextextended(
      v_org::text || ':' || v_table || ':' || v_entity::text,0
    ));

    select version into v_current
    from public.sync_entities
    where organization_id=v_org
      and entity_table=v_table
      and entity_uuid=v_entity;
    v_current := coalesce(v_current,0);

    if v_current <> v_base then
      v_conflicts := v_conflicts || jsonb_build_array(
        jsonb_build_object(
          'event_uuid',v_uuid,
          'entity_table',v_table,
          'entity_uuid',v_entity,
          'expected_version',v_current,
          'base_version',v_base
        )
      );
      continue;
    end if;

    v_next := v_current + 1;
    insert into public.sync_entities(
      organization_id,entity_table,entity_uuid,payload,version,deleted,updated_by,updated_at
    ) values (
      v_org,v_table,v_entity,v_payload,v_next,v_op='DELETE',auth.uid(),now()
    )
    on conflict(organization_id,entity_table,entity_uuid) do update
      set payload=excluded.payload,
          version=excluded.version,
          deleted=excluded.deleted,
          updated_by=excluded.updated_by,
          updated_at=now();

    insert into public.sync_events(
      organization_id,event_uuid,entity_table,entity_uuid,operation,payload,
      entity_version,device_uuid,actor_user_id
    ) values (
      v_org,v_uuid,v_table,v_entity,v_op,v_payload,v_next,v_device,auth.uid()
    );

    v_accepted := v_accepted || jsonb_build_array(v_uuid);
    v_count := v_count + 1;
  end loop;

  return jsonb_build_object(
    'accepted',v_accepted,
    'conflicts',v_conflicts,
    'accepted_count',v_count
  );
end;
$$;

create or replace function public.pull_sync_events(p_after_id bigint default 0,p_limit int default 200)
returns jsonb
language plpgsql
security definer
set search_path = public, auth, pg_temp
as $$
declare
  v_org uuid := public.current_org_id();
  v_events jsonb;
  v_cursor bigint;
begin
  if auth.uid() is null or v_org is null then
    raise exception 'ACTIVE_MEMBERSHIP_REQUIRED';
  end if;
  if not exists (
    select 1 from public.organization_members
    where organization_id=v_org and user_id=auth.uid() and active
  ) then raise exception 'ACTIVE_MEMBERSHIP_REQUIRED'; end if;

  select coalesce(jsonb_agg(to_jsonb(x) order by x.id),'[]'::jsonb),
         coalesce(max(x.id),greatest(p_after_id,0))
    into v_events,v_cursor
  from (
    select id,event_uuid,entity_table,entity_uuid,operation,payload,
           entity_version,device_uuid,actor_user_id,created_at
    from public.sync_events
    where organization_id=v_org and id>greatest(coalesce(p_after_id,0),0)
    order by id
    limit least(greatest(coalesce(p_limit,200),1),500)
  ) x;

  return jsonb_build_object('events',v_events,'next_cursor',v_cursor);
end;
$$;

revoke all on function public.can_sync_entity(text,text) from public, anon;
revoke all on function public.register_device(uuid,text) from public, anon;
revoke all on function public.push_sync_events(jsonb) from public, anon;
revoke all on function public.pull_sync_events(bigint,int) from public, anon;
grant execute on function public.register_device(uuid,text) to authenticated;
grant execute on function public.push_sync_events(jsonb) to authenticated;
grant execute on function public.pull_sync_events(bigint,int) to authenticated;
