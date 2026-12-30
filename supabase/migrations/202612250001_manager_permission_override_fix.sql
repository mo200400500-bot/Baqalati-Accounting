-- REVIEW DRAFT: DO NOT DEPLOY until PostgreSQL integration tests pass.
-- Fixes the mismatch between Migration 15's manager override contract and
-- Migration 22's early MANAGER bypass. OWNER remains immutable full access.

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
  if p_table is null or p_operation is null then return false; end if;
  if p_operation not in ('INSERT','UPDATE','DELETE') then return false; end if;

  -- Never authorize unsupported or internal entities, including for management.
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
  if v_role = 'OWNER' then return true; end if;

  -- Employee roles cannot issue tombstones. Managers may, unless the owner
  -- explicitly disabled writes for this entity.
  if p_operation = 'DELETE' and v_role <> 'MANAGER' then return false; end if;

  v_override := coalesce(v_permissions -> p_table, '{}'::jsonb);
  if jsonb_typeof(v_override) = 'object' and v_override ? 'write' then
    -- Malformed overrides must fail closed; never interpret a string/number as permission.
    if jsonb_typeof(v_override -> 'write') is distinct from 'boolean' then
      return false;
    end if;
    if (v_override -> 'write') = 'false'::jsonb then
      return false;
    end if;
  elsif jsonb_typeof(v_override) is distinct from 'object' then
    return false;
  end if;

  if v_role = 'MANAGER' then return true; end if;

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

  -- A true override may not expand an employee role's fixed ceiling.
  return true;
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

  if not public.can_sync_entity(new.entity_table, v_operation) then
    raise exception 'ENTITY_PERMISSION_DENIED';
  end if;

  -- OWNER bypasses employee-specific derived-data validation, not entity bounds.
  if v_role = 'OWNER' then return new; end if;

  -- Manager overrides are enforced above; do not bypass can_sync_entity.
  if v_role = 'MANAGER' then return new; end if;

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

-- Existing function ACLs and the existing trigger binding are preserved by
-- CREATE OR REPLACE. This migration intentionally does not alter table data.
