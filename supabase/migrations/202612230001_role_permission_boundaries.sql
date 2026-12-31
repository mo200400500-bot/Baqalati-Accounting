-- REVIEW DRAFT: tighten employee write boundaries without changing the local SQLite schema.
-- DO NOT DEPLOY until invoice/stock/journal derived-event validation and PostgreSQL tests are complete.

create or replace function public.can_sync_entity(
  p_table text,
  p_operation text
)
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
  v_allowed boolean;
begin
  select role, permissions
    into v_role, v_permissions
  from public.organization_members
  where user_id = auth.uid()
    and organization_id = public.current_org_id()
    and active;

  if v_role is null then
    return false;
  end if;

  if p_table not in (
    'products','product_units','parties','invoices',
    'invoice_items','stock_movements','cash_entries',
    'journal_entries','journal_vouchers','expenses',
    'currencies','cash_accounts','party_balances',
    'annual_closings','annual_opening_balances'
  ) then
    return false;
  end if;

  if p_operation not in ('INSERT','UPDATE','DELETE') then
    return false;
  end if;

  if v_role in ('OWNER','MANAGER') then
    return true;
  end if;

  if p_operation = 'DELETE' or p_table = 'cash_accounts' then
    return false;
  end if;

  v_allowed := case v_role
    when 'ACCOUNTANT' then p_table in (
      'parties','invoices','invoice_items','stock_movements',
      'cash_entries','journal_entries','journal_vouchers',
      'expenses','party_balances','annual_closings',
      'annual_opening_balances'
    )
    when 'CASHIER' then p_table in (
      'parties','invoices','invoice_items',
      'stock_movements','cash_entries','party_balances'
    )
    when 'INVENTORY' then p_table in (
      'products','product_units','stock_movements'
    )
    else false
  end;

  if not v_allowed then
    return false;
  end if;

  v_override := coalesce(v_permissions -> p_table, '{}'::jsonb);

  if jsonb_typeof(v_override) = 'object'
     and v_override ? 'write' then
    if jsonb_typeof(v_override -> 'write') is distinct from 'boolean' then
      return false;
    end if;
    return (v_override -> 'write') = 'true'::jsonb;
  end if;

  return true;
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
  v_exchange_rate numeric;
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
    if jsonb_typeof(p_payload -> 'amount') is distinct from 'number'
       or jsonb_typeof(p_payload -> 'exchange_rate') is distinct from 'number' then
      return false;
    end if;
    v_amount := (p_payload ->> 'amount')::numeric;
    v_exchange_rate := (p_payload ->> 'exchange_rate')::numeric;
    v_party_uuid := nullif(p_payload #>> '{_sync_refs,party_id}','')::uuid;
    v_source_uuid := nullif(p_payload #>> '{_sync_refs,source_id}','')::uuid;
  exception when others then
    return false;
  end;

  if v_type not in ('IN','OUT') or v_amount is null or v_amount <= 0
     or v_amount::text in ('NaN','Infinity','-Infinity')
     or v_exchange_rate is null or v_exchange_rate <= 0
     or v_exchange_rate::text in ('NaN','Infinity','-Infinity') then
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
       or jsonb_typeof(v_parent -> 'exchange_rate') is distinct from 'number'
       or abs((v_parent ->> 'exchange_rate')::numeric - v_exchange_rate) >= 0.000001
       or coalesce(v_parent #>> '{_sync_refs,party_id}','') is distinct from coalesce(v_party_uuid::text,'') then
      return false;
    end if;
    if v_party_uuid is null then
      -- A raw device-local party_id without a stable synchronized reference
      -- must never be accepted as an unlinked invoice payment.
      if p_payload ->> 'party_id' is not null
         or p_payload ->> 'party_type' is not null then
        return false;
      end if;
    elsif upper(coalesce(p_payload ->> 'party_type','')) <>
          (case v_source when 'SALE' then 'CUSTOMER' else 'SUPPLIER' end)
       or not exists (
         select 1 from public.sync_entities p
         where p.organization_id=p_org and p.entity_table='parties'
           and p.entity_uuid=v_party_uuid and not p.deleted
           and upper(coalesce(p.payload ->> 'type','')) =
               (case v_source when 'SALE' then 'CUSTOMER' else 'SUPPLIER' end)
       ) then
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
    if v_role <> 'ACCOUNTANT' or v_source_uuid is null or v_type <> 'OUT'
       or v_party_uuid is not null
       or p_payload ->> 'party_id' is not null
       or p_payload ->> 'party_type' is not null then
      return false;
    end if;
    select payload into v_parent
    from public.sync_entities x
    where x.organization_id=p_org and x.entity_table='expenses'
      and x.entity_uuid=v_source_uuid and not x.deleted;
    if not found then return false; end if;
    if upper(coalesce(v_parent ->> 'currency_code','')) <> v_currency
       or jsonb_typeof(v_parent -> 'exchange_rate') is distinct from 'number'
       or abs((v_parent ->> 'exchange_rate')::numeric - v_exchange_rate) >= 0.000001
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

-- Keep the trigger validator aligned with the cumulative employee cash validator.
create or replace function public.is_valid_sync_cash_entry(
  p_organization_id uuid,
  p_role text,
  p_entity_uuid uuid,
  p_payload jsonb
)
returns boolean
language plpgsql
volatile
security definer
set search_path = public, pg_temp
as $$
declare
  v_source text := p_payload ->> 'source';
  v_direction text := p_payload ->> 'type';
  v_currency text := p_payload ->> 'currency_code';
  v_source_ref text := nullif(p_payload #>> '{_sync_refs,source_id}', '');
  v_party_ref text := nullif(p_payload #>> '{_sync_refs,party_id}', '');
  v_party_type text := p_payload ->> 'party_type';
  v_parent jsonb;
  v_parent_party_ref text;
  v_expected_type text;
  v_expected_direction text;
  v_balance_payload jsonb;
  v_balance_entity uuid;
  v_last_balance_event bigint;
  v_pending_balance_delta numeric := 0;
  v_amount numeric;
  v_exchange_rate numeric;
begin
  -- Align trigger validation with the cumulative employee cash validator.
  -- This avoids the old full-payment check rejecting partial SALE/PURCHASE/EXPENSE rows.
  -- Settlement and manual checks below remain unchanged, including balance ceilings.
  if upper(coalesce(v_source, '')) in ('SALE','PURCHASE','EXPENSE') then
    return public.valid_employee_cash_entry(
      p_organization_id, p_entity_uuid, p_payload
    );
  end if;

  if p_role not in ('ACCOUNTANT','CASHIER')
     or jsonb_typeof(p_payload -> 'amount') is distinct from 'number'
     or jsonb_typeof(p_payload -> 'exchange_rate') is distinct from 'number'
     or v_currency is null or length(v_currency) = 0 then
    return false;
  end if;

  v_amount := (p_payload ->> 'amount')::numeric;
  v_exchange_rate := (p_payload ->> 'exchange_rate')::numeric;
  if v_amount <= 0 or v_exchange_rate <= 0 then return false; end if;
  if not exists (
    select 1 from public.sync_entities
    where organization_id = p_organization_id
      and entity_table = 'currencies'
      and not deleted
      and payload ->> 'code' = v_currency
      and payload ->> 'active' = '1'
  ) then return false; end if;

  if v_source in ('SALE','PURCHASE') then
    if p_role = 'CASHIER' and v_source <> 'SALE' then return false; end if;
    select payload into v_parent
    from public.sync_entities
    where organization_id = p_organization_id
      and entity_table = 'invoices'
      and entity_uuid::text = lower(v_source_ref)
      and not deleted;
    if not found then return false; end if;

    v_expected_type := v_source;
    v_expected_direction := case v_source when 'SALE' then 'IN' else 'OUT' end;
    if v_parent ->> 'type' is distinct from v_expected_type
       or v_direction is distinct from v_expected_direction
       or jsonb_typeof(v_parent -> 'paid') is distinct from 'number'
       or abs(v_amount - (v_parent ->> 'paid')::numeric) >= 0.000001
       or v_currency is distinct from v_parent ->> 'currency_code'
       or jsonb_typeof(v_parent -> 'exchange_rate') is distinct from 'number'
       or abs(v_exchange_rate - (v_parent ->> 'exchange_rate')::numeric) >= 0.000001 then
      return false;
    end if;

    v_parent_party_ref := nullif(v_parent #>> '{_sync_refs,party_id}', '');
    if v_parent_party_ref is distinct from v_party_ref then return false; end if;
    if v_parent_party_ref is null then
      if p_payload ->> 'party_id' is not null or v_party_type is not null then return false; end if;
    else
      if v_party_type is distinct from (case v_source when 'SALE' then 'CUSTOMER' else 'SUPPLIER' end)
         or not exists (
           select 1 from public.sync_entities
           where organization_id = p_organization_id
             and entity_table = 'parties'
             and entity_uuid::text = lower(v_party_ref)
             and not deleted
             and payload ->> 'type' = v_party_type
         ) then
        return false;
      end if;
    end if;

    if exists (
      select 1 from public.sync_entities
      where organization_id = p_organization_id
        and entity_table = 'cash_entries'
        and entity_uuid <> p_entity_uuid
        and not deleted
        and payload ->> 'source' = v_source
        and payload #>> '{_sync_refs,source_id}' = v_source_ref
    ) then return false; end if;
    return true;
  end if;

  if v_source = 'EXPENSE' and p_role = 'ACCOUNTANT' then
    select payload into v_parent
    from public.sync_entities
    where organization_id = p_organization_id
      and entity_table = 'expenses'
      and entity_uuid::text = lower(v_source_ref)
      and not deleted;
    return found
      and v_direction = 'OUT'
      and v_parent ->> 'from_cash' = '1'
      and jsonb_typeof(v_parent -> 'amount') = 'number'
      and abs(v_amount - (v_parent ->> 'amount')::numeric) < 0.000001
      and v_currency = v_parent ->> 'currency_code'
      and jsonb_typeof(v_parent -> 'exchange_rate') = 'number'
      and abs(v_exchange_rate - (v_parent ->> 'exchange_rate')::numeric) < 0.000001;
  end if;

  if v_source = 'SETTLEMENT' and v_party_ref is not null
     and v_source_ref = v_party_ref
     and (p_role = 'ACCOUNTANT' or (p_role = 'CASHIER' and v_party_type = 'CUSTOMER')) then
    select payload into v_parent
    from public.sync_entities
    where organization_id = p_organization_id
      and entity_table = 'parties'
      and entity_uuid::text = lower(v_party_ref)
      and not deleted;
    if not found or v_parent ->> 'type' is distinct from v_party_type then return false; end if;
    v_expected_direction := case v_party_type when 'CUSTOMER' then 'IN' when 'SUPPLIER' then 'OUT' else null end;
    if v_direction is distinct from v_expected_direction then return false; end if;

    select entity_uuid, payload into v_balance_entity, v_balance_payload
    from public.sync_entities
    where organization_id = p_organization_id
      and entity_table = 'party_balances'
      and not deleted
      and payload #>> '{_sync_refs,party_id}' = v_party_ref
      and payload ->> 'currency_code' = v_currency;
    if not found or jsonb_typeof(v_balance_payload -> 'balance') is distinct from 'number' then return false; end if;

    select coalesce(max(id), 0) into v_last_balance_event
    from public.sync_events
    where organization_id = p_organization_id
      and entity_table = 'party_balances'
      and entity_uuid = v_balance_entity;

    v_pending_balance_delta := public.sync_party_ledger_delta(
      p_organization_id, v_party_ref, v_parent ->> 'type', v_currency, false, v_last_balance_event
    );

    return v_amount <= (v_balance_payload ->> 'balance')::numeric + v_pending_balance_delta + 0.000001;
  end if;

  if v_source = 'MANUAL' and p_role = 'ACCOUNTANT' then
    return v_direction in ('IN','OUT')
      and coalesce(p_payload ->> 'source_id', '0') = '0'
      and p_payload ->> 'party_id' is null
      and v_party_type is null
      and v_party_ref is null
      and v_source_ref is null;
  end if;
  return false;
end;
$$;

-- Keep the trigger validator aligned with the cumulative employee cash validator.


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
      elsif upper(coalesce(v_payload ->> 'source',''))='SETTLEMENT' then
        -- Different cash-entry UUIDs can settle the same party concurrently.
        -- Serialize by party and currency before validating its remaining balance.
        perform pg_advisory_xact_lock(hashtextextended(
          v_org::text || ':cash-party:' ||
          coalesce(v_payload #>> '{_sync_refs,party_id}','') || ':' ||
          coalesce(v_payload ->> 'currency_code',''),0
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
