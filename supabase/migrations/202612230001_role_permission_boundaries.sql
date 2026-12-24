-- REVIEW DRAFT: tighten employee write boundaries without changing the local SQLite schema.
-- DO NOT DEPLOY until invoice/stock/journal derived-event validation and PostgreSQL tests are complete.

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
  if p_table not in (
    'products','product_units','parties','invoices','invoice_items',
    'stock_movements','cash_entries','journal_entries','journal_vouchers',
    'expenses','currencies','cash_accounts','party_balances',
    'annual_closings','annual_opening_balances'
  ) then return false; end if;
  if p_operation not in ('INSERT','UPDATE','DELETE') then return false; end if;

  if v_role in ('OWNER','MANAGER') then return true; end if;

  -- These are hard ceilings and cannot be bypassed by per-entity overrides.
  if p_operation = 'DELETE' or p_table = 'cash_accounts' then return false; end if;

  v_override := coalesce(v_permissions -> p_table, '{}'::jsonb);
  if jsonb_typeof(v_override) = 'object' and v_override ? 'write' then
    if jsonb_typeof(v_override -> 'write') is distinct from 'boolean' then
      return false;
    end if;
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

-- Cash entries created by employee roles must be backed by a synchronized business
-- object. This prevents a cashier/accountant from fabricating arbitrary cash rows.
create or replace function public.valid_employee_cash_entry(p_org uuid, p_entity uuid, p_payload jsonb)
returns boolean
language plpgsql
volatile
security definer
set search_path = public, auth, pg_temp
as $$
declare
  v_role text;
  v_source text := upper(coalesce(p_payload ->> 'source',''));
  v_type text := upper(coalesce(p_payload ->> 'type',''));
  v_currency text := upper(coalesce(p_payload ->> 'currency_code',''));
  v_party_uuid uuid;
  v_source_uuid uuid;
  v_amount numeric;
  v_parent jsonb;
  v_prior_amount numeric := 0;
  v_bad_prior boolean := false;
begin
  select role into v_role
  from public.organization_members
  where organization_id=p_org and user_id=auth.uid() and active;

  if v_role is null then return false; end if;
  if v_role in ('OWNER','MANAGER') then return true; end if;
  if v_role not in ('ACCOUNTANT','CASHIER') then return false; end if;

  begin
    v_amount := nullif(p_payload ->> 'amount','')::numeric;
    v_party_uuid := nullif(p_payload #>> '{_sync_refs,party_id}','')::uuid;
    v_source_uuid := nullif(p_payload #>> '{_sync_refs,source_id}','')::uuid;
  exception when others then
    return false;
  end;

  if v_type not in ('IN','OUT') or v_amount is null or v_amount <= 0
     or v_amount::text in ('NaN','Infinity','-Infinity') then
    return false;
  end if;
  if v_currency !~ '^[A-Z0-9]{3,8}$' then return false; end if;

  -- Built-in currencies are known at every installation; custom currencies must
  -- already exist in the same organization's synchronized entity set.
  if v_currency not in ('YER','SAR','USD') and not exists (
    select 1 from public.sync_entities c
    where c.organization_id=p_org and c.entity_table='currencies'
      and not c.deleted and upper(c.payload ->> 'code')=v_currency
  ) then return false; end if;

  if v_party_uuid is not null and not exists (
    select 1 from public.sync_entities p
    where p.organization_id=p_org and p.entity_table='parties'
      and p.entity_uuid=v_party_uuid and not p.deleted
  ) then return false; end if;

  if v_source in ('SALE','PURCHASE') then
    if v_source_uuid is null or (v_role='CASHIER' and v_source='PURCHASE') then return false; end if;
    select payload into v_parent
    from public.sync_entities i
    where i.organization_id=p_org and i.entity_table='invoices'
      and i.entity_uuid=v_source_uuid and not i.deleted;
    if not found then return false; end if;
    if upper(coalesce(v_parent ->> 'type','')) <> v_source
       or upper(coalesce(v_parent ->> 'currency_code','')) <> v_currency
       or coalesce(v_parent #>> '{_sync_refs,party_id}','') is distinct from coalesce(v_party_uuid::text,'') then
      return false;
    end if;
    -- Serialize all employee cash rows for the same invoice in push_sync_events,
    -- then enforce a cumulative ceiling. Checking each row independently allowed
    -- several individually-valid receipts to exceed the invoice's paid amount.
    select coalesce(sum(
             case when (payload ->> 'amount') ~ '^[0-9]+([.][0-9]+)?$'
                  then (payload ->> 'amount')::numeric else 0 end
           ),0),
           coalesce(bool_or(coalesce(payload ->> 'amount','') !~ '^[0-9]+([.][0-9]+)?$'),false)
      into v_prior_amount, v_bad_prior
    from public.sync_entities
    where organization_id=p_org and entity_table='cash_entries'
      and entity_uuid<>p_entity and not deleted
      and upper(coalesce(payload ->> 'source',''))=v_source
      and upper(coalesce(payload ->> 'type',''))=v_type
      and upper(coalesce(payload ->> 'currency_code',''))=v_currency
      and payload #>> '{_sync_refs,source_id}'=v_source_uuid::text;
    if v_bad_prior then return false; end if;

    begin
      if v_amount + v_prior_amount > coalesce(nullif(v_parent ->> 'paid','')::numeric,0) + 0.000001 then
        return false;
      end if;
    exception when others then
      return false;
    end;
    return (v_source='SALE' and v_type='IN') or (v_source='PURCHASE' and v_type='OUT');

  elsif v_source='SETTLEMENT' then
    if v_source_uuid is null or v_party_uuid is null or v_source_uuid<>v_party_uuid then
      return false;
    end if;
    select payload into v_parent
    from public.sync_entities p
    where p.organization_id=p_org and p.entity_table='parties'
      and p.entity_uuid=v_source_uuid and not p.deleted;
    if not found then return false; end if;
    if v_role='CASHIER' then
      return v_type='IN' and upper(coalesce(v_parent ->> 'type',''))='CUSTOMER';
    end if;
    return (v_type='IN' and upper(coalesce(v_parent ->> 'type',''))='CUSTOMER')
        or (v_type='OUT' and upper(coalesce(v_parent ->> 'type',''))='SUPPLIER');

  elsif v_source='EXPENSE' then
    if v_role <> 'ACCOUNTANT' or v_source_uuid is null or v_type <> 'OUT' then
      return false;
    end if;
    select payload into v_parent
    from public.sync_entities x
    where x.organization_id=p_org and x.entity_table='expenses'
      and x.entity_uuid=v_source_uuid and not x.deleted;
    if not found then return false; end if;
    if upper(coalesce(v_parent ->> 'currency_code','')) <> v_currency
       or coalesce(v_parent ->> 'from_cash','0') not in ('1','true','TRUE') then
      return false;
    end if;
    select coalesce(sum(
             case when (payload ->> 'amount') ~ '^[0-9]+([.][0-9]+)?$'
                  then (payload ->> 'amount')::numeric else 0 end
           ),0),
           coalesce(bool_or(coalesce(payload ->> 'amount','') !~ '^[0-9]+([.][0-9]+)?$'),false)
      into v_prior_amount, v_bad_prior
    from public.sync_entities
    where organization_id=p_org and entity_table='cash_entries'
      and entity_uuid<>p_entity and not deleted
      and upper(coalesce(payload ->> 'source',''))='EXPENSE'
      and upper(coalesce(payload ->> 'type',''))='OUT'
      and upper(coalesce(payload ->> 'currency_code',''))=v_currency
      and payload #>> '{_sync_refs,source_id}'=v_source_uuid::text;
    if v_bad_prior then return false; end if;
    begin
      return v_amount + v_prior_amount <= coalesce(nullif(v_parent ->> 'amount','')::numeric,0) + 0.000001;
    exception when others then
      return false;
    end;

  elsif v_source='MANUAL' then
    -- Manual cash entries are an accountant/management workflow, never a cashier workflow.
    return v_role='ACCOUNTANT';
  end if;

  return false;
end;
$$;

revoke all on function public.valid_employee_cash_entry(uuid,uuid,jsonb) from public, anon, authenticated;
-- Retire the earlier helper signature so callers cannot bypass the entity-aware checks.
drop function if exists public.valid_employee_cash_entry(uuid,jsonb);

-- Preserve the exact idempotent acknowledgement/version semantics from the prior
-- migration; add only the employee cash-entry validation at the event boundary.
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
  v_rejected jsonb := '[]'::jsonb;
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
      where d.organization_id=v_org and d.device_uuid=v_device
        and d.user_id=auth.uid() and d.active
    ) then
      raise exception 'DEVICE_NOT_REGISTERED';
    end if;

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
      v_accepted := v_accepted || jsonb_build_array(v_uuid);
      v_accepted_versions := v_accepted_versions ||
        jsonb_build_object(v_uuid::text,v_existing.entity_version);
      continue;
    end if;

    if v_table='cash_entries' then
      -- Lock by the referenced invoice/expense, not just by the cash-row UUID,
      -- so two devices cannot concurrently pass the cumulative amount check.
      if upper(coalesce(v_payload ->> 'source','')) in ('SALE','PURCHASE','EXPENSE') then
        perform pg_advisory_xact_lock(hashtextextended(
          v_org::text || ':cash-source:' || coalesce(v_payload #>> '{_sync_refs,source_id}',''),0
        ));
      end if;
    end if;

    if v_table='cash_entries'
       and not public.valid_employee_cash_entry(v_org,v_entity,v_payload) then
      v_rejected := v_rejected || jsonb_build_array(
        jsonb_build_object('event_uuid',v_uuid,'error','CASH_ENTRY_REFERENCE_INVALID')
      );
      continue;
    end if;

    select version into v_current
    from public.sync_entities
    where organization_id=v_org and entity_table=v_table and entity_uuid=v_entity;
    v_current := coalesce(v_current,0);
    if v_current <> v_base then
      v_conflicts := v_conflicts || jsonb_build_array(
        jsonb_build_object('event_uuid',v_uuid,'entity_table',v_table,
          'entity_uuid',v_entity,'expected_version',v_current,'base_version',v_base)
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
      set payload=excluded.payload,version=excluded.version,deleted=excluded.deleted,
          updated_by=excluded.updated_by,updated_at=now();

    insert into public.sync_events(
      organization_id,event_uuid,entity_table,entity_uuid,operation,payload,
      entity_version,device_uuid,actor_user_id
    ) values (
      v_org,v_uuid,v_table,v_entity,v_op,v_payload,v_next,v_device,auth.uid()
    );
    v_accepted := v_accepted || jsonb_build_array(v_uuid);
    v_accepted_versions := v_accepted_versions || jsonb_build_object(v_uuid::text,v_next);
    v_count := v_count + 1;
  end loop;

  return jsonb_build_object(
    'accepted',v_accepted,'accepted_versions',v_accepted_versions,
    'conflicts',v_conflicts,'rejected',v_rejected,'accepted_count',v_count
  );
end;
$$;

revoke all on function public.push_sync_events(jsonb) from public, anon;
grant execute on function public.push_sync_events(jsonb) to authenticated;
