-- REVIEW DRAFT: DO NOT DEPLOY.
-- Accountant writes to several derived ledger entities are not yet validated
-- by role-specific server-side invariants and PostgreSQL integration tests.
-- Keep per-entity overrides within each role's ceiling. Management roles retain
-- full access; employee overrides may restrict, but never expand, role access.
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
  v_allowed boolean;
  v_override jsonb;
begin
  if p_operation not in ('INSERT','UPDATE','DELETE') then return false; end if;

  if p_table not in (
    'products','product_units','parties','invoices','invoice_items',
    'stock_movements','cash_entries','journal_entries','journal_vouchers',
    'expenses','currencies','cash_accounts','party_balances',
    'annual_closings','annual_opening_balances'
  ) then return false; end if;


  select role, permissions
    into v_role, v_permissions
  from public.organization_members
  where user_id = auth.uid()
    and organization_id = public.current_org_id()
    and active;

  if v_role is null then return false; end if;

  -- OWNER and MANAGER retain full operations on supported entities only.
  if v_role in ('OWNER','MANAGER') then return true; end if;


  if p_operation = 'DELETE' then return false; end if;

  v_allowed := case v_role
    when 'ACCOUNTANT' then p_table in (
      'parties','invoices','invoice_items','stock_movements',
      'cash_entries','journal_entries','journal_vouchers','expenses',
      'party_balances','annual_closings','annual_opening_balances'
    )
    when 'CASHIER' then p_table in (
      'parties','invoices','invoice_items','stock_movements',
      'cash_entries','party_balances'
    )
    when 'INVENTORY' then p_table in ('products','product_units','stock_movements')
    else false
  end;
  if not v_allowed then return false; end if;

  v_override := coalesce(v_permissions -> p_table, '{}'::jsonb);
  if jsonb_typeof(v_override) = 'object'
     and jsonb_typeof(v_override -> 'write') = 'boolean' then
    return (v_override -> 'write') = 'true'::jsonb;
  end if;
  return true;
end;
$$;

create or replace function public.is_sync_customer_ref(p_organization_id uuid, p_entity_ref text)
returns boolean
language sql
stable
security definer
set search_path = public, pg_temp
as $$
  select p_entity_ref is not null and exists (
    select 1
    from public.sync_entities
    where organization_id = p_organization_id
      and entity_table = 'parties'
      and entity_uuid::text = lower(p_entity_ref)
      and not deleted
      and payload ->> 'type' = 'CUSTOMER'
  )
$$;

create or replace function public.is_sync_sale_invoice_ref(p_organization_id uuid, p_entity_ref text)
returns boolean
language sql
stable
security definer
set search_path = public, pg_temp
as $$
  select p_entity_ref is not null and exists (
    select 1
    from public.sync_entities
    where organization_id = p_organization_id
      and entity_table = 'invoices'
      and entity_uuid::text = lower(p_entity_ref)
      and not deleted
      and payload ->> 'type' = 'SALE'
  )
$$;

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

create or replace function public.sync_party_ledger_delta(
  p_organization_id uuid,
  p_party_ref text,
  p_party_type text,
  p_currency text,
  p_base_currency boolean,
  p_after_event_id bigint
)
returns numeric
language plpgsql
volatile
security definer
set search_path = public, pg_temp
as $$
declare
  v_event record;
  v_previous jsonb;
  v_previous_operation text;
  v_new_amount numeric;
  v_old_amount numeric;
  v_delta numeric := 0;
begin
  for v_event in
    select id, entity_table, entity_uuid, entity_version, operation, payload
    from public.sync_events
    where organization_id = p_organization_id
      and id > p_after_event_id
      and entity_table in ('invoices','cash_entries')
    order by id
  loop
    v_new_amount := 0;
    v_old_amount := 0;
    v_previous := null;
    v_previous_operation := null;
    if v_event.entity_version > 1 then
      select payload, operation into v_previous, v_previous_operation
      from public.sync_events
      where organization_id = p_organization_id
        and entity_table = v_event.entity_table
        and entity_uuid = v_event.entity_uuid
        and entity_version = v_event.entity_version - 1;
    end if;

    if v_event.operation <> 'DELETE' then
      if v_event.entity_table = 'invoices'
         and v_event.payload ->> 'type' = (case p_party_type when 'CUSTOMER' then 'SALE' else 'PURCHASE' end)
         and v_event.payload #>> '{_sync_refs,party_id}' = p_party_ref
         and (p_currency is null or v_event.payload ->> 'currency_code' = p_currency)
         and jsonb_typeof(v_event.payload -> 'total') = 'number'
         and jsonb_typeof(v_event.payload -> 'paid') = 'number' then
        v_new_amount := (v_event.payload ->> 'total')::numeric - (v_event.payload ->> 'paid')::numeric;
        if p_base_currency then
          v_new_amount := v_new_amount * (v_event.payload ->> 'exchange_rate')::numeric;
        end if;
      elsif v_event.entity_table = 'cash_entries'
         and v_event.payload ->> 'source' = 'SETTLEMENT'
         and v_event.payload ->> 'type' = (case p_party_type when 'CUSTOMER' then 'IN' else 'OUT' end)
         and v_event.payload ->> 'party_type' = p_party_type
         and v_event.payload #>> '{_sync_refs,party_id}' = p_party_ref
         and (p_currency is null or v_event.payload ->> 'currency_code' = p_currency)
         and jsonb_typeof(v_event.payload -> 'amount') = 'number' then
        v_new_amount := -(v_event.payload ->> 'amount')::numeric;
        if p_base_currency then
          v_new_amount := v_new_amount * (v_event.payload ->> 'exchange_rate')::numeric;
        end if;
      end if;
    end if;

    if v_previous is not null and v_previous_operation <> 'DELETE' then
      if v_event.entity_table = 'invoices'
         and v_previous ->> 'type' = (case p_party_type when 'CUSTOMER' then 'SALE' else 'PURCHASE' end)
         and v_previous #>> '{_sync_refs,party_id}' = p_party_ref
         and (p_currency is null or v_previous ->> 'currency_code' = p_currency)
         and jsonb_typeof(v_previous -> 'total') = 'number'
         and jsonb_typeof(v_previous -> 'paid') = 'number' then
        v_old_amount := (v_previous ->> 'total')::numeric - (v_previous ->> 'paid')::numeric;
        if p_base_currency then
          v_old_amount := v_old_amount * (v_previous ->> 'exchange_rate')::numeric;
        end if;
      elsif v_event.entity_table = 'cash_entries'
         and v_previous ->> 'source' = 'SETTLEMENT'
         and v_previous ->> 'type' = (case p_party_type when 'CUSTOMER' then 'IN' else 'OUT' end)
         and v_previous ->> 'party_type' = p_party_type
         and v_previous #>> '{_sync_refs,party_id}' = p_party_ref
         and (p_currency is null or v_previous ->> 'currency_code' = p_currency)
         and jsonb_typeof(v_previous -> 'amount') = 'number' then
        v_old_amount := -(v_previous ->> 'amount')::numeric;
        if p_base_currency then
          v_old_amount := v_old_amount * (v_previous ->> 'exchange_rate')::numeric;
        end if;
      end if;
    end if;
    v_delta := v_delta + v_new_amount - v_old_amount;
  end loop;
  return v_delta;
end;
$$;

create or replace function public.is_valid_sync_customer_party_balance(
  p_organization_id uuid,
  p_entity_uuid uuid,
  p_version bigint,
  p_payload jsonb
)
returns boolean
language plpgsql
volatile
security definer
set search_path = public, pg_temp
as $$
declare
  v_party_ref text := nullif(p_payload #>> '{_sync_refs,party_id}', '');
  v_party_type text;
  v_currency text := p_payload ->> 'currency_code';
  v_previous numeric := 0;
  v_last_event bigint := 0;
  v_expected numeric;
begin
  if jsonb_typeof(p_payload -> 'balance') is distinct from 'number'
     or v_currency is null
     or not public.is_sync_customer_ref(p_organization_id, v_party_ref)
     or not exists (
       select 1 from public.sync_entities
       where organization_id = p_organization_id
         and entity_table = 'currencies'
         and not deleted
         and payload ->> 'code' = v_currency
         and payload ->> 'active' = '1'
     ) then
    return false;
  end if;

  if p_version > 1 then
    select (payload ->> 'balance')::numeric into v_previous
    from public.sync_events
    where organization_id = p_organization_id
      and entity_table = 'party_balances'
      and entity_uuid = p_entity_uuid
      and entity_version = p_version - 1;
    if not found then return false; end if;
    select coalesce(max(id), 0) into v_last_event
    from public.sync_events
    where organization_id = p_organization_id
      and entity_table = 'party_balances'
      and entity_uuid = p_entity_uuid
      and entity_version < p_version;
  end if;

  select payload ->> 'type' into v_party_type
  from public.sync_entities
  where organization_id = p_organization_id
    and entity_table = 'parties'
    and entity_uuid::text = lower(v_party_ref)
    and not deleted;
  if not found or v_party_type not in ('CUSTOMER','SUPPLIER') then return false; end if;

  v_expected := v_previous + public.sync_party_ledger_delta(
    p_organization_id, v_party_ref, v_party_type, v_currency, false, v_last_event
  );
  return abs((p_payload ->> 'balance')::numeric - v_expected) < 0.000001;
end;
$$;

create or replace function public.is_valid_sync_customer_party_total(
  p_organization_id uuid,
  p_entity_uuid uuid,
  p_version bigint,
  p_payload jsonb
)
returns boolean
language plpgsql
volatile
security definer
set search_path = public, pg_temp
as $$
declare
  v_previous numeric := 0;
  v_last_event bigint := 0;
  v_expected numeric;
begin
  if p_payload ->> 'type' is distinct from 'CUSTOMER'
     or jsonb_typeof(p_payload -> 'balance') is distinct from 'number' then
    return false;
  end if;

  if p_version > 1 then
    select (payload ->> 'balance')::numeric into v_previous
    from public.sync_events
    where organization_id = p_organization_id
      and entity_table = 'parties'
      and entity_uuid = p_entity_uuid
      and entity_version = p_version - 1;
    if not found then return false; end if;
    select coalesce(max(id), 0) into v_last_event
    from public.sync_events
    where organization_id = p_organization_id
      and entity_table = 'parties'
      and entity_uuid = p_entity_uuid
      and entity_version < p_version;
  end if;

  v_expected := v_previous + public.sync_party_ledger_delta(
    p_organization_id, p_entity_uuid::text, 'CUSTOMER', null, true, v_last_event
  );
  return abs((p_payload ->> 'balance')::numeric - v_expected) < 0.000001;
end;
$$;

create or replace function public.enforce_sync_entity_role_bounds()
returns trigger
language plpgsql
security definer
set search_path = public, auth, pg_temp
as $$
declare
  v_role text;
  v_party_ref text := nullif(new.payload #>> '{_sync_refs,party_id}', '');
  v_invoice_ref text := nullif(new.payload #>> '{_sync_refs,invoice_id}', '');
  v_source_ref text := nullif(new.payload #>> '{_sync_refs,source_id}', '');
  v_operation text;
  v_valid boolean := false;
begin
  select role into v_role
  from public.organization_members
  where organization_id = new.organization_id
    and user_id = auth.uid()
    and active;

  if v_role is null then raise exception 'ACTIVE_MEMBERSHIP_REQUIRED'; end if;

  v_operation := case
    when new.deleted then 'DELETE'
    when new.version = 1 then 'INSERT'
    else 'UPDATE'
  end;
  if not public.can_sync_entity(
    new.entity_table,
    v_operation
  ) then
    raise exception 'ENTITY_PERMISSION_DENIED';
  end if;
  -- Management roles bypass employee-specific validation only after entity bounds.
  if v_role in ('OWNER','MANAGER') then return new; end if;
  if v_role in ('ACCOUNTANT','CASHIER') and new.entity_table = 'cash_entries' then
    if not public.is_valid_sync_cash_entry(
      new.organization_id, v_role, new.entity_uuid, new.payload
    ) then
      raise exception 'ENTITY_PERMISSION_DENIED';
    end if;
    return new;
  end if;
  if v_role <> 'CASHIER' then return new; end if;

  v_valid := case new.entity_table
    when 'parties' then
      public.is_valid_sync_customer_party_total(
        new.organization_id, new.entity_uuid, new.version, new.payload
      )
    when 'invoices' then
      new.payload ->> 'type' = 'SALE'
      and (
        new.payload ->> 'party_id' is null
        or public.is_sync_customer_ref(new.organization_id, v_party_ref)
      )
    when 'invoice_items' then
      public.is_sync_sale_invoice_ref(new.organization_id, v_invoice_ref)
    when 'stock_movements' then
      new.payload ->> 'source' = 'SALE'
      and public.is_sync_sale_invoice_ref(new.organization_id, v_source_ref)
    when 'party_balances' then
      public.is_valid_sync_customer_party_balance(
        new.organization_id, new.entity_uuid, new.version, new.payload
      )
    else false
  end;

  if not v_valid then raise exception 'ENTITY_PERMISSION_DENIED'; end if;
  return new;
end;
$$;

revoke all on function public.is_sync_customer_ref(uuid,text) from public, anon, authenticated;
revoke all on function public.is_sync_sale_invoice_ref(uuid,text) from public, anon, authenticated;
revoke all on function public.is_valid_sync_cash_entry(uuid,text,uuid,jsonb) from public, anon, authenticated;
revoke all on function public.sync_party_ledger_delta(uuid,text,text,text,boolean,bigint) from public, anon, authenticated;
revoke all on function public.is_valid_sync_customer_party_balance(uuid,uuid,bigint,jsonb) from public, anon, authenticated;
revoke all on function public.is_valid_sync_customer_party_total(uuid,uuid,bigint,jsonb) from public, anon, authenticated;
revoke all on function public.enforce_sync_entity_role_bounds() from public, anon, authenticated;

revoke insert, update, delete on table public.sync_entities from public, anon, authenticated;
revoke insert, update, delete on table public.sync_events from public, anon, authenticated;

drop trigger if exists sync_entity_role_bounds on public.sync_entities;
create trigger sync_entity_role_bounds
before insert or update on public.sync_entities
for each row execute function public.enforce_sync_entity_role_bounds();
