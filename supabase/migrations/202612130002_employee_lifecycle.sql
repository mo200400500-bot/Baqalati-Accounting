-- Baqalati employee lifecycle management.
-- Apply after 202612120001_baqalati_cloud_foundation.sql and
-- 202612130001_cloud_security_hardening.sql.
-- Mutations are atomic: membership change and audit entry commit together.

create or replace function public.manage_organization_member(
  p_actor_user_id uuid,
  p_target_user_id uuid,
  p_action text,
  p_role text default null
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
  v_target_active boolean;
  v_new_role text;
  v_audit_action text;
begin
  if p_actor_user_id is null or p_target_user_id is null
     or p_actor_user_id = p_target_user_id then
    raise exception 'INVALID_MEMBER_TARGET';
  end if;

  select organization_id, role into v_org, v_actor_role
  from public.organization_members
  where user_id = p_actor_user_id and active
  limit 1;

  if v_org is null or v_actor_role not in ('OWNER','MANAGER') then
    raise exception 'MANAGER_PERMISSION_REQUIRED';
  end if;

  select role, active into v_target_role, v_target_active
  from public.organization_members
  where organization_id = v_org and user_id = p_target_user_id
  for update;

  if v_target_role is null then raise exception 'MEMBER_NOT_FOUND'; end if;
  if v_target_role = 'OWNER' then raise exception 'OWNER_CANNOT_BE_MANAGED'; end if;
  if v_actor_role = 'MANAGER' and v_target_role = 'MANAGER' then
    raise exception 'MANAGER_CANNOT_MANAGE_MANAGER';
  end if;

  if p_action = 'SUSPEND' then
    if not v_target_active then raise exception 'MEMBER_ALREADY_SUSPENDED'; end if;
    update public.organization_members set active = false
      where organization_id = v_org and user_id = p_target_user_id;
    v_audit_action := 'MEMBER_SUSPENDED';
    v_new_role := v_target_role;
  elsif p_action = 'REACTIVATE' then
    if v_target_active then raise exception 'MEMBER_ALREADY_ACTIVE'; end if;
    update public.organization_members set active = true
      where organization_id = v_org and user_id = p_target_user_id;
    v_audit_action := 'MEMBER_REACTIVATED';
    v_new_role := v_target_role;
  elsif p_action = 'CHANGE_ROLE' then
    v_new_role := upper(coalesce(p_role,''));
    if v_new_role not in ('MANAGER','ACCOUNTANT','CASHIER','INVENTORY','VIEWER') then
      raise exception 'INVALID_ROLE';
    end if;
    if v_actor_role = 'MANAGER' and v_new_role not in ('ACCOUNTANT','CASHIER','INVENTORY','VIEWER') then
      raise exception 'ROLE_NOT_ALLOWED';
    end if;
    update public.organization_members set role = v_new_role
      where organization_id = v_org and user_id = p_target_user_id;
    v_audit_action := 'MEMBER_ROLE_CHANGED';
  else
    raise exception 'INVALID_MEMBER_ACTION';
  end if;

  insert into public.organization_audit_log(
    organization_id, actor_user_id, target_user_id, action, details
  ) values (
    v_org, p_actor_user_id, p_target_user_id, v_audit_action,
    jsonb_build_object(
      'old_role', v_target_role,
      'new_role', v_new_role,
      'was_active', v_target_active,
      'is_active', case when p_action = 'SUSPEND' then false
                        when p_action = 'REACTIVATE' then true
                        else v_target_active end
    )
  );

  return jsonb_build_object(
    'organization_id', v_org,
    'user_id', p_target_user_id,
    'role', v_new_role,
    'active', case when p_action = 'SUSPEND' then false
                   when p_action = 'REACTIVATE' then true
                   else v_target_active end,
    'action', p_action
  );
end;
$$;

revoke all on function public.manage_organization_member(uuid,uuid,text,text) from public, anon, authenticated;
grant execute on function public.manage_organization_member(uuid,uuid,text,text) to service_role;
