-- Idempotent sync acknowledgements with authoritative entity versions.
-- Additive migration: historical migrations remain unchanged.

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
  v_accepted_versions jsonb := '{}'::jsonb;
  v_existing public.sync_events%rowtype;
begin
  if auth.uid() is null or v_org is null then
    raise exception 'ACTIVE_MEMBERSHIP_REQUIRED';
  end if;

  if p_events is null
     or jsonb_typeof(p_events) is distinct from 'array'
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
    ) then
      raise exception 'ENTITY_NOT_ALLOWED';
    end if;

    if v_op is null or v_op not in ('INSERT','UPDATE','DELETE') then
      raise exception 'OPERATION_NOT_ALLOWED';
    end if;

    if not public.can_sync_entity(v_table,v_op) then
      raise exception 'ENTITY_PERMISSION_DENIED';
    end if;

    if not exists (
      select 1 from public.organization_devices d
      where d.organization_id=v_org
        and d.device_uuid=v_device
        and d.user_id=auth.uid()
        and d.active
    ) then
      raise exception 'DEVICE_NOT_REGISTERED';
    end if;

    -- Lock event then entity, including retries, before reading its current version.
    perform pg_advisory_xact_lock(
      hashtextextended(v_org::text || ':event:' || v_uuid::text,0)
    );
    perform pg_advisory_xact_lock(hashtextextended(
      v_org::text || ':' || v_table || ':' || v_entity::text,0
    ));

    select * into v_existing
    from public.sync_events
    where organization_id=v_org and event_uuid=v_uuid;

    if found then
      if v_existing.entity_table is distinct from v_table
         or v_existing.entity_uuid is distinct from v_entity
         or v_existing.operation is distinct from v_op
         or v_existing.device_uuid is distinct from v_device
         or v_existing.payload is distinct from v_payload
         or v_existing.actor_user_id is distinct from auth.uid() then
        raise exception 'EVENT_UUID_REUSE_MISMATCH';
      end if;

      select version into v_current
      from public.sync_entities
      where organization_id=v_org
        and entity_table=v_table
        and entity_uuid=v_entity;

      if not found then
        raise exception 'SYNC_ENTITY_MISSING_FOR_ACKNOWLEDGED_EVENT';
      end if;

      v_accepted := v_accepted || jsonb_build_array(v_uuid);
      v_accepted_versions := v_accepted_versions ||
        jsonb_build_object(v_uuid::text,v_current);
      continue;
    end if;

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
    v_accepted_versions := v_accepted_versions ||
      jsonb_build_object(v_uuid::text,v_next);
    v_count := v_count + 1;
  end loop;

  return jsonb_build_object(
    'accepted',v_accepted,
    'accepted_versions',v_accepted_versions,
    'conflicts',v_conflicts,
    'accepted_count',v_count
  );
end;
$$;

revoke all on function public.push_sync_events(jsonb) from public, anon;
grant execute on function public.push_sync_events(jsonb) to authenticated;
