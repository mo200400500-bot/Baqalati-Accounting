begin;

create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions, auth, pg_temp;
select plan(44);

-- Fixed IDs make failures repeatable. The test transaction rolls back all fixtures.
insert into auth.users (id, aud, role, email, encrypted_password, raw_app_meta_data, raw_user_meta_data)
values
  ('00000000-0000-4000-8000-000000000001','authenticated','authenticated','audit-owner@tests.invalid','', '{}'::jsonb,'{}'::jsonb),
  ('00000000-0000-4000-8000-000000000002','authenticated','authenticated','audit-manager@tests.invalid','', '{}'::jsonb,'{}'::jsonb),
  ('00000000-0000-4000-8000-000000000003','authenticated','authenticated','audit-accountant@tests.invalid','', '{}'::jsonb,'{}'::jsonb),
  ('00000000-0000-4000-8000-000000000004','authenticated','authenticated','audit-cashier@tests.invalid','', '{}'::jsonb,'{}'::jsonb),
  ('00000000-0000-4000-8000-000000000005','authenticated','authenticated','audit-inventory@tests.invalid','', '{}'::jsonb,'{}'::jsonb),
  ('00000000-0000-4000-8000-000000000006','authenticated','authenticated','audit-viewer@tests.invalid','', '{}'::jsonb,'{}'::jsonb),
  ('00000000-0000-4000-8000-000000000007','authenticated','authenticated','audit-other-owner@tests.invalid','', '{}'::jsonb,'{}'::jsonb);

insert into public.organizations (id, name, owner_user_id) values
  ('10000000-0000-4000-8000-000000000001','Audit primary','00000000-0000-4000-8000-000000000001'),
  ('10000000-0000-4000-8000-000000000002','Audit isolated','00000000-0000-4000-8000-000000000007');

insert into public.organization_members (organization_id,user_id,role,permissions) values
  ('10000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000001','OWNER','{"all":true}'),
  ('10000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000002','MANAGER','{"invoices":{"write":false},"expenses":{"write":"false"}}'),
  ('10000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000003','ACCOUNTANT','{"products":{"write":true},"cash_accounts":{"write":true},"expenses":{"write":false},"journal_entries":{"write":"false"}}'),
  ('10000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000004','CASHIER','{"expenses":{"write":true}}'),
  ('10000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000005','INVENTORY','{"invoices":{"write":true}}'),
  ('10000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000006','VIEWER','{"products":{"write":true}}'),
  ('10000000-0000-4000-8000-000000000002','00000000-0000-4000-8000-000000000007','OWNER','{"all":true}');

insert into public.organization_devices (organization_id,user_id,device_uuid,device_name) values
  ('10000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000001','30000000-0000-4000-8000-000000000001','owner-test'),
  ('10000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000003','30000000-0000-4000-8000-000000000003','accountant-test'),
  ('10000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000006','30000000-0000-4000-8000-000000000006','viewer-test'),
  ('10000000-0000-4000-8000-000000000002','00000000-0000-4000-8000-000000000007','30000000-0000-4000-8000-000000000007','other-test');

create or replace function pg_temp.can_sync_as(p_user uuid, p_table text, p_operation text)
returns boolean language plpgsql as $$
begin
  perform set_config('request.jwt.claim.sub', p_user::text, true);
  return public.can_sync_entity(p_table,p_operation);
end;
$$;

-- Seed canonical parent records as the owner so employee trigger checks have real references.
set local request.jwt.claim.sub = '00000000-0000-4000-8000-000000000001';
insert into public.sync_entities (organization_id,entity_table,entity_uuid,payload,version,deleted,updated_by) values
  ('10000000-0000-4000-8000-000000000001','currencies','20000000-0000-4000-8000-000000000001','{"code":"YER","active":1}',1,false,'00000000-0000-4000-8000-000000000001'),
  ('10000000-0000-4000-8000-000000000001','currencies','20000000-0000-4000-8000-000000000002','{"code":"EUR","active":1}',1,false,'00000000-0000-4000-8000-000000000001'),
  ('10000000-0000-4000-8000-000000000001','invoices','20000000-0000-4000-8000-000000000011','{"type":"SALE","paid":40,"currency_code":"YER","exchange_rate":1,"_sync_refs":{}}',1,false,'00000000-0000-4000-8000-000000000001'),
  ('10000000-0000-4000-8000-000000000001','invoices','20000000-0000-4000-8000-000000000012','{"type":"SALE","paid":40,"currency_code":"YER","exchange_rate":1,"_sync_refs":{}}',1,false,'00000000-0000-4000-8000-000000000001'),
  ('10000000-0000-4000-8000-000000000001','parties','20000000-0000-4000-8000-000000000021','{"type":"CUSTOMER","balance":50}',1,false,'00000000-0000-4000-8000-000000000001'),
  ('10000000-0000-4000-8000-000000000001','party_balances','20000000-0000-4000-8000-000000000022','{"balance":50,"currency_code":"YER","_sync_refs":{"party_id":"20000000-0000-4000-8000-000000000021"}}',1,false,'00000000-0000-4000-8000-000000000001'),
  ('10000000-0000-4000-8000-000000000001','expenses','20000000-0000-4000-8000-000000000031','{"amount":5,"from_cash":1,"currency_code":"YER","exchange_rate":1}',1,false,'00000000-0000-4000-8000-000000000001'),
  ('10000000-0000-4000-8000-000000000001','cash_entries','20000000-0000-4000-8000-000000000041','{"source":"SALE","type":"IN","amount":35,"currency_code":"YER","exchange_rate":1,"_sync_refs":{"source_id":"20000000-0000-4000-8000-000000000012"}}',1,false,'00000000-0000-4000-8000-000000000001');

-- Model a competing settlement that committed first: the second device must see
-- its event and may only consume the remaining balance.
insert into public.sync_events (organization_id,event_uuid,entity_table,entity_uuid,operation,payload,entity_version,device_uuid,actor_user_id) values
  ('10000000-0000-4000-8000-000000000001','40000000-0000-4000-8000-000000000005','cash_entries','20000000-0000-4000-8000-000000000042','INSERT',
   '{"source":"SETTLEMENT","type":"IN","amount":30,"currency_code":"YER","exchange_rate":1,"party_type":"CUSTOMER","_sync_refs":{"party_id":"20000000-0000-4000-8000-000000000021","source_id":"20000000-0000-4000-8000-000000000021"}}',
   1,'30000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000001');

-- Role ceilings and immutable entity bounds.
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000001','products','DELETE'),true,'owner can delete supported products');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000001','cash_accounts','DELETE'),true,'owner retains cash account management');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000001','internal_secrets','INSERT'),false,'owner cannot write unsupported entities');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000002','products','DELETE'),true,'manager can delete supported entities');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000002','invoices','UPDATE'),false,'manager false override is enforced');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000002','expenses','UPDATE'),false,'manager malformed string override fails closed');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000002','cash_accounts','INSERT'),true,'manager retains cash account writes without override');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000002','internal_secrets','INSERT'),false,'manager cannot write unsupported entities');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000003','invoices','INSERT'),true,'accountant can write invoices');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000003','products','INSERT'),false,'accountant true override cannot widen role ceiling');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000003','cash_accounts','UPDATE'),false,'accountant cannot write cash accounts even with true override');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000003','expenses','UPDATE'),false,'accountant false override restricts allowed entity');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000003','journal_entries','UPDATE'),false,'accountant malformed string override fails closed');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000003','invoices','DELETE'),false,'accountant cannot delete');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000004','invoices','INSERT'),true,'cashier can write invoices');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000004','expenses','INSERT'),false,'cashier true override cannot widen role ceiling');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000004','cash_accounts','INSERT'),false,'cashier cannot write cash accounts');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000004','invoices','DELETE'),false,'cashier cannot delete');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000005','products','UPDATE'),true,'inventory can update products');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000005','invoices','INSERT'),false,'inventory true override cannot widen role ceiling');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000005','products','DELETE'),false,'inventory cannot delete');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000006','products','INSERT'),false,'viewer cannot write despite true override');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000006','cash_accounts','DELETE'),false,'viewer cannot write cash accounts');

select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000002',null,'INSERT'),false,'null entity is rejected');
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000002','invoices',null),false,'null operation is rejected');
update public.organization_members set permissions = jsonb_set(permissions,'{invoices}','null'::jsonb) where user_id = '00000000-0000-4000-8000-000000000002' and organization_id = '10000000-0000-4000-8000-000000000001';
select is(pg_temp.can_sync_as('00000000-0000-4000-8000-000000000002','invoices','UPDATE'),false,'JSON null permission override fails closed');
-- The derived validator resolves the active role from auth.uid(); run these cases as the accountant.
set local request.jwt.claim.sub = '00000000-0000-4000-8000-000000000003';
-- Derived cash checks: source, direction, amount, currency/rate, parent and balance.
select ok(public.is_valid_sync_cash_entry('10000000-0000-4000-8000-000000000001','ACCOUNTANT','20000000-0000-4000-8000-000000000051','{"source":"SALE","type":"IN","amount":40,"currency_code":"YER","exchange_rate":1,"_sync_refs":{"source_id":"20000000-0000-4000-8000-000000000011"}}'),'exact sale receipt matches its invoice');
select ok(not public.is_valid_sync_cash_entry('10000000-0000-4000-8000-000000000001','ACCOUNTANT','20000000-0000-4000-8000-000000000052','{"source":"SALE","type":"OUT","amount":40,"currency_code":"YER","exchange_rate":1,"_sync_refs":{"source_id":"20000000-0000-4000-8000-000000000011"}}'),'wrong receipt direction is rejected');
select ok(not public.is_valid_sync_cash_entry('10000000-0000-4000-8000-000000000001','ACCOUNTANT','20000000-0000-4000-8000-000000000053','{"source":"SALE","type":"IN","amount":41,"currency_code":"YER","exchange_rate":1,"_sync_refs":{"source_id":"20000000-0000-4000-8000-000000000011"}}'),'receipt above invoice paid amount is rejected');
select ok(not public.is_valid_sync_cash_entry('10000000-0000-4000-8000-000000000001','ACCOUNTANT','20000000-0000-4000-8000-000000000054','{"source":"SALE","type":"IN","amount":10,"currency_code":"YER","exchange_rate":1,"_sync_refs":{"source_id":"20000000-0000-4000-8000-000000000012"}}'),'cumulative receipts above invoice paid amount are rejected');
select ok(not public.is_valid_sync_cash_entry('10000000-0000-4000-8000-000000000001','ACCOUNTANT','20000000-0000-4000-8000-000000000055','{"source":"SALE","type":"IN","amount":40,"currency_code":"EUR","exchange_rate":1,"_sync_refs":{"source_id":"20000000-0000-4000-8000-000000000011"}}'),'currency mismatch is rejected');
select ok(not public.is_valid_sync_cash_entry('10000000-0000-4000-8000-000000000001','ACCOUNTANT','20000000-0000-4000-8000-000000000056','{"source":"SALE","type":"IN","amount":40,"currency_code":"YER","exchange_rate":2,"_sync_refs":{"source_id":"20000000-0000-4000-8000-000000000011"}}'),'exchange rate mismatch is rejected');
select ok(public.is_valid_sync_cash_entry('10000000-0000-4000-8000-000000000001','ACCOUNTANT','20000000-0000-4000-8000-000000000057','{"source":"EXPENSE","type":"OUT","amount":5,"currency_code":"YER","exchange_rate":1,"_sync_refs":{"source_id":"20000000-0000-4000-8000-000000000031"}}'),'expense cash entry matches its expense');
select ok(not public.is_valid_sync_cash_entry('10000000-0000-4000-8000-000000000001','ACCOUNTANT','20000000-0000-4000-8000-000000000058','{"source":"EXPENSE","type":"OUT","amount":6,"currency_code":"YER","exchange_rate":1,"_sync_refs":{"source_id":"20000000-0000-4000-8000-000000000031"}}'),'expense amount tampering is rejected');
select ok(not public.is_valid_sync_cash_entry('10000000-0000-4000-8000-000000000001','ACCOUNTANT','20000000-0000-4000-8000-000000000063','{"source":"EXPENSE","type":"OUT","amount":5,"currency_code":"YER","exchange_rate":1,"party_type":"CUSTOMER","_sync_refs":{"source_id":"20000000-0000-4000-8000-000000000031","party_id":"20000000-0000-4000-8000-000000000021"}}'),'expense cannot be attached to a party');
select ok(not public.is_valid_sync_cash_entry('10000000-0000-4000-8000-000000000001','ACCOUNTANT','20000000-0000-4000-8000-000000000064','{"source":"SALE","type":"IN","amount":10,"currency_code":"YER","exchange_rate":1,"party_id":7,"_sync_refs":{"source_id":"20000000-0000-4000-8000-000000000011"}}'),'unlinked device-local party id is rejected');
select ok(public.is_valid_sync_cash_entry('10000000-0000-4000-8000-000000000001','ACCOUNTANT','20000000-0000-4000-8000-000000000059','{"source":"SETTLEMENT","type":"IN","amount":20,"currency_code":"YER","exchange_rate":1,"party_type":"CUSTOMER","_sync_refs":{"party_id":"20000000-0000-4000-8000-000000000021","source_id":"20000000-0000-4000-8000-000000000021"}}'),'settlement after a competing committed event may use only remaining balance');
select ok(not public.is_valid_sync_cash_entry('10000000-0000-4000-8000-000000000001','ACCOUNTANT','20000000-0000-4000-8000-000000000060','{"source":"SETTLEMENT","type":"IN","amount":21,"currency_code":"YER","exchange_rate":1,"party_type":"CUSTOMER","_sync_refs":{"party_id":"20000000-0000-4000-8000-000000000021","source_id":"20000000-0000-4000-8000-000000000021"}}'),'competing settlement cannot spend already settled balance');

-- RPC boundary and idempotent acknowledgement/version behavior.
set local request.jwt.claim.sub = '00000000-0000-4000-8000-000000000003';
select is((public.push_sync_events(jsonb_build_array(jsonb_build_object(
  'event_uuid','40000000-0000-4000-8000-000000000001','entity_table','cash_entries',
  'entity_uuid','20000000-0000-4000-8000-000000000061','operation','INSERT','base_version',0,
  'device_uuid','30000000-0000-4000-8000-000000000003',
  'payload','{"source":"SALE","type":"IN","amount":41,"currency_code":"YER","exchange_rate":1,"_sync_refs":{"source_id":"20000000-0000-4000-8000-000000000011"}}'::jsonb
)))->'rejected'->0->>'error'),'CASH_ENTRY_REFERENCE_INVALID','push rejects manipulated derived receipt');

set local request.jwt.claim.sub = '00000000-0000-4000-8000-000000000001';
select is((public.push_sync_events(jsonb_build_array(jsonb_build_object(
  'event_uuid','40000000-0000-4000-8000-000000000002','entity_table','products',
  'entity_uuid','20000000-0000-4000-8000-000000000071','operation','INSERT','base_version',0,
  'device_uuid','30000000-0000-4000-8000-000000000001','payload','{"name":"first"}'::jsonb
)))->'accepted_versions'->>'40000000-0000-4000-8000-000000000002'),'1','first event receives authoritative version');
select is((public.push_sync_events(jsonb_build_array(jsonb_build_object(
  'event_uuid','40000000-0000-4000-8000-000000000002','entity_table','products',
  'entity_uuid','20000000-0000-4000-8000-000000000071','operation','INSERT','base_version',0,
  'device_uuid','30000000-0000-4000-8000-000000000001','payload','{"name":"first"}'::jsonb
)))->'accepted_versions'->>'40000000-0000-4000-8000-000000000002'),'1','exact retry ACK retains the original event version');
select is(jsonb_array_length((public.push_sync_events(jsonb_build_array(jsonb_build_object(
  'event_uuid','40000000-0000-4000-8000-000000000003','entity_table','products',
  'entity_uuid','20000000-0000-4000-8000-000000000071','operation','UPDATE','base_version',0,
  'device_uuid','30000000-0000-4000-8000-000000000001','payload','{"name":"stale"}'::jsonb
)))->'conflicts')),1,'stale concurrent base version becomes a conflict');

select ok(position('cash-party:' in pg_get_functiondef('public.push_sync_events(jsonb)'::regprocedure)) > 0,'settlements serialize by party before balance validation');

-- Another organization cannot read the first organization's event stream.
set local request.jwt.claim.sub = '00000000-0000-4000-8000-000000000007';
select is(jsonb_array_length(public.pull_sync_events(0,200)->'events'),0,'pull is isolated to the active organization');

select * from finish();
rollback;
