-- Owner-controlled per-entity write overrides. This migration is additive and
-- is not applied to the production Supabase project by this change.
-- Keep the audit action constraint in sync with the action written below.
alter table public.organization_audit_log
  drop constraint if exists organization_audit_log_action_check;
alter table public.organization_audit_log
  add constraint organization_audit_log_action_check check (action in (
    'DEVICE_REGISTERED','MEMBER_ROLE_CHANGED','MEMBER_SUSPENDED',
    'MEMBER_REACTIVATED','MEMBER_PERMISSIONS_CHANGED'
  ));

create or replace function public.manage_organization_member_permissions(
  p_actor_user_id uuid,
  p_target_user_id uuid,
  p_permissions jsonb
)
returns jsonb
language plpgsql
security definer
set search_path = public, auth, pg_temp
as $$
declare
  v_org uuid;
  v_actor_role text;
  v_target_role text;
  v_old_permissions jsonb;
  v_table text;
  v_rule jsonb;
begin
  if p_actor_user_id is null or p_target_user_id is null
     or p_actor_user_id = p_target_user_id then
    raise exception 'INVALID_MEMBER_TARGET';
  end if;
  if jsonb_typeof(p_permissions) is distinct from 'object' then
    raise exception 'INVALID_PERMISSIONS_OBJECT';
  end if;

  select organization_id, role into v_org, v_actor_role
  from public.organization_members
  where user_id = p_actor_user_id and active
  limit 1;
  if v_org is null or v_actor_role <> 'OWNER' then
    raise exception 'OWNER_PERMISSION_REQUIRED';
  end if;

  select role, permissions into v_target_role, v_old_permissions
  from public.organization_members
  where organization_id = v_org and user_id = p_target_user_id
  for update;
  if v_target_role is null then raise exception 'MEMBER_NOT_FOUND'; end if;
  if v_target_role = 'OWNER' then raise exception 'OWNER_CANNOT_BE_MANAGED'; end if;

  for v_table, v_rule in select key, value from jsonb_each(p_permissions) loop
    if v_table not in (
      'products','product_units','parties','invoices','invoice_items',
      'stock_movements','cash_entries','journal_entries','journal_vouchers',
      'expenses','currencies','cash_accounts','party_balances',
      'annual_closings','annual_opening_balances'
    ) then raise exception 'INVALID_PERMISSION_ENTITY'; end if;
    if jsonb_typeof(v_rule) is distinct from 'object'
       or (v_rule - 'write') <> '{}'::jsonb
       or not (v_rule ? 'write')
       or jsonb_typeof(v_rule->'write') is distinct from 'boolean' then
      raise exception 'INVALID_PERMISSION_RULE';
    end if;
  end loop;

  update public.organization_members
  set permissions = p_permissions
  where organization_id = v_org and user_id = p_target_user_id;

  insert into public.organization_audit_log(
    organization_id,actor_user_id,target_user_id,action,details
  ) values (
    v_org,p_actor_user_id,p_target_user_id,'MEMBER_PERMISSIONS_CHANGED',
    jsonb_build_object('old_permissions',coalesce(v_old_permissions,'{}'::jsonb),
                       'new_permissions',p_permissions)
  );

  return jsonb_build_object(
    'organization_id',v_org,
    'user_id',p_target_user_id,
    'permissions',p_permissions
  );
end;
$$;

revoke all on function public.manage_organization_member_permissions(uuid,uuid,jsonb)
  from public, anon, authenticated;
grant execute on function public.manage_organization_member_permissions(uuid,uuid,jsonb)
  to service_role;

-- A manager has full write access by default, but an owner may override it
-- for a specific entity. Keep the owner as the immutable full-access role.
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
  if v_role = 'OWNER' then return true; end if;

  v_override := coalesce(v_permissions -> p_table, '{}'::jsonb);
  if jsonb_typeof(v_override) = 'object'
     and v_override ? 'write' then
    return (v_override -> 'write') = 'true'::jsonb;
  end if;

  if v_role = 'MANAGER' then return true; end if;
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
