import { createClient } from '@supabase/supabase-js';
import { mkdir, readFile, writeFile } from 'node:fs/promises';

const url = process.env.API_URL ?? process.env.SUPABASE_URL;
const serviceKey = process.env.SERVICE_ROLE_KEY ?? process.env.SUPABASE_SERVICE_ROLE_KEY;
if (!url || !serviceKey) throw new Error('Local Supabase API_URL and SERVICE_ROLE_KEY are required');

const admin = createClient(url, serviceKey, { auth: { persistSession: false, autoRefreshToken: false } });
const contract = JSON.parse(await readFile('e2e/contracts/reservation-lifecycle.v1.json', 'utf8'));
const password = process.env.E2E_TEST_PASSWORD ?? 'Solux-E2E-Local-Only-2026!';
const users = {
  admin: { email: 'e2e.admin@solux.invalid', full_name: 'SOLUX E2E Admin', role: 'admin', operational_role: null },
  engineer: { email: 'e2e.engineer@solux.invalid', full_name: 'SOLUX E2E Engineer', role: 'support', operational_role: 'engineer' },
  operator: { email: 'e2e.operator@solux.invalid', full_name: 'SOLUX E2E Operator', role: 'support', operational_role: 'operator' }
};

async function findAuthUser(email) {
  for (let page = 1; ; page += 1) {
    const { data, error } = await admin.auth.admin.listUsers({ page, perPage: 1000 });
    if (error) throw error;
    const match = data.users.find(user => user.email?.toLowerCase() === email.toLowerCase());
    if (match) return match;
    if (data.users.length < 1000) return null;
  }
}

const ids = {};
for (const [key, profile] of Object.entries(users)) {
  const existing = await findAuthUser(profile.email);
  let user;
  if (existing) {
    const { data, error } = await admin.auth.admin.updateUserById(existing.id, {
      password,
      email_confirm: true,
      user_metadata: { ...existing.user_metadata, full_name: profile.full_name, role: profile.role }
    });
    if (error) throw error;
    user = data.user;
  } else {
    const { data, error } = await admin.auth.admin.createUser({
      email: profile.email,
      password,
      email_confirm: true,
      user_metadata: { full_name: profile.full_name, role: profile.role }
    });
    if (error) throw error;
    user = data.user;
  }
  ids[key] = user.id;

  const { error: profileError } = await admin.from('profiles').update({
    role: profile.role,
    operational_role: profile.operational_role,
    is_active: true,
    full_name: profile.full_name
  }).eq('id', user.id);
  if (profileError) throw profileError;
}

const grants = [
  [ids.admin, 'jobs.assign_engineer'],
  [ids.admin, 'jobs.read_team'],
  [ids.admin, 'jobs.quotation.write'],
  [ids.admin, 'jobs.quotation.share'],
  ...['jobs.read_team', 'jobs.assign_operators', 'jobs.budget.write', 'jobs.forecast.write', 'jobs.labor.write', 'jobs.status.write', 'jobs.close', 'jobs.quotation.write', 'jobs.quotation.share'].map(action => [ids.engineer, action]),
  [ids.operator, 'jobs.read_team'],
  [ids.operator, 'jobs.consumption.write']
];

const { data: existingGrants, error: existingGrantsError } = await admin
  .from('job_action_permissions')
  .select('id,user_id,action_key,expires_at')
  .in('user_id', Object.values(ids))
  .is('revoked_at', null);
if (existingGrantsError) throw existingGrantsError;

const grantsByKey = new Map(existingGrants.map(grant => [`${grant.user_id}:${grant.action_key}`, grant]));
for (const [user_id, action_key] of grants) {
  const existing = grantsByKey.get(`${user_id}:${action_key}`);
  if (existing) {
    if (existing.expires_at && new Date(existing.expires_at).getTime() <= Date.now()) {
      const { error } = await admin.from('job_action_permissions')
        .update({ expires_at: null, granted_by: ids.admin, granted_at: new Date().toISOString(), grant_reason: 'Deterministic local E2E fixture' })
        .eq('id', existing.id);
      if (error) throw error;
    }
    continue;
  }

  const { error } = await admin.from('job_action_permissions').insert({
    user_id,
    action_key,
    granted_by: ids.admin,
    grant_reason: 'Deterministic local E2E fixture'
  });
  if (error) throw error;
}

const productPayload = {
  name: 'E2E Cable Solar',
  sku: 'SOLUX-E2E-P0-CABLE',
  category: 'E2E',
  unit: 'rollo',
  description: 'Fixture exclusivo de DB local descartable',
  default_cost: contract.estimate.consumablesCup,
  default_markup_percent: (contract.closeout.consumablesChargeCup / contract.closeout.consumablesCostCup - 1) * 100,
  is_active: true
};
const { data: existingProduct, error: productLookupError } = await admin
  .from('consumable_products')
  .select('id')
  .eq('sku', productPayload.sku)
  .maybeSingle();
if (productLookupError) throw productLookupError;

let product;
if (existingProduct) {
  const { data, error } = await admin.from('consumable_products')
    .update(productPayload)
    .eq('id', existingProduct.id)
    .select('id')
    .single();
  if (error) throw error;
  product = data;
} else {
  const { data, error } = await admin.from('consumable_products')
    .insert(productPayload)
    .select('id')
    .single();
  if (error) throw error;
  product = data;
}

const output = {
  password,
  users: Object.fromEntries(Object.entries(users).map(([key, user]) => [key, {
    ...user, id: ids[key], password
  }])),
  consumableProductId: product.id
};
await mkdir('artifacts/e2e', { recursive: true });
await writeFile('artifacts/e2e/local-fixtures.json', JSON.stringify(output, null, 2));
const localProperties = [
  'e2e_admin_email=' + users.admin.email,
  'e2e_admin_password=' + password,
  'e2e_engineer_email=' + users.engineer.email,
  'e2e_engineer_password=' + password,
  'e2e_operator_email=' + users.operator.email,
  'e2e_operator_password=' + password,
  'e2e_consumable_product_id=' + product.id
].join('\\n') + '\\n';
await writeFile('facturador/e2e.local.properties', localProperties);
console.log('Local E2E identities and consumable fixture provisioned.');
