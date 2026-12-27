import { expect, test } from '@playwright/test';
import { createClient } from '@supabase/supabase-js';
import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { execFileSync } from 'node:child_process';
const contract = JSON.parse(await readFile('e2e/contracts/reservation-lifecycle.v1.json', 'utf8'));
const fixtures = JSON.parse(await readFile('artifacts/e2e/local-fixtures.json', 'utf8'));

// Prefer local Supabase credentials as a coherent set; avoid mixing local URL with remote .env keys.
const url = process.env.API_URL ?? process.env.VITE_SUPABASE_URL ?? process.env.SUPABASE_URL;
const anonKey =
  process.env.ANON_KEY ??
  process.env.VITE_SUPABASE_ANON_KEY ??
  process.env.SUPABASE_ANON_KEY;
const serviceKey =
  process.env.SERVICE_ROLE_KEY ??
  process.env.SUPABASE_SERVICE_ROLE_KEY;
if (!url) throw new Error('E2E: falta VITE_SUPABASE_URL o API_URL en .env/entorno.');
if (!anonKey) throw new Error('E2E: falta VITE_SUPABASE_ANON_KEY en .env/entorno.');
if (!serviceKey) throw new Error('E2E: falta SERVICE_ROLE_KEY o SUPABASE_SERVICE_ROLE_KEY en entorno local.');
const makeClient = () => createClient(url, anonKey, { auth: { persistSession: false, autoRefreshToken: false } });
async function signIn(kind: 'admin' | 'engineer' | 'operator') {
  const client = makeClient();
  const user = fixtures.users[kind];
  const { error } = await client.auth.signInWithPassword({ email: user.email, password: user.password });
  if (error) throw error;
  return client;
}
async function rpc(client: ReturnType<typeof makeClient>, name: string, args: Record<string, unknown>) {
  const { data, error } = await client.rpc(name, args);
  if (error) throw new Error(`${name}: ${error.message}`);
  return data;
}

test('Web: reserva pública, asignación, levantamiento, previsión, cotización, consumo, cierre y pagos', async ({ page }) => {
  const fixture = contract.reservation;
  await page.goto('/reservas');
  await page.getByLabel('Fecha preferida').fill(fixture.preferredDate);
  await page.getByLabel('Nombre completo').fill(fixture.customerName);
  await page.getByLabel('Correo').fill(fixture.customerEmail);
  await page.getByLabel('Teléfono / WhatsApp').fill(fixture.customerPhone);
  await page.getByLabel('Zona / dirección aproximada').fill(fixture.address);
  await page.getByLabel('Franja horaria').selectOption(fixture.preferredTimeSlot);
  await page.getByRole('button', { name: /Solicitar visita técnica/ }).click();
  await expect(page.getByRole('heading', { name: 'Solicitud registrada' })).toBeVisible();
  const trackingCode = (await page.locator('.code-value').innerText()).trim();
  expect(trackingCode).toMatch(/^SLX-[A-F0-9]{32}$/);

  const admin = createClient(url, serviceKey, { auth: { persistSession: false, autoRefreshToken: false } });
  const { data: reservation, error: lookupError } = await admin.from('reservations')
    .select('id,status,assigned_to,tracking_code')
    .eq('tracking_code', trackingCode).single();
  if (lookupError) throw lookupError;
  expect(reservation.status).toBe('pending');

  const adminClient = await signIn('admin');
  const engineer = await signIn('engineer');
  const operator = await signIn('operator');
  const engineerId = fixtures.users.engineer.id;
  const operatorId = fixtures.users.operator.id;

  await rpc(adminClient, 'admin_assign_reservation_engineer', {
    p_reservation_id: reservation.id, p_engineer_id: engineerId
  });
  await rpc(engineer, 'admin_update_reservation_status', {
    p_reservation_id: reservation.id, p_status: 'confirmed'
  });
  await rpc(engineer, 'save_reservation_technical_survey', {
    p_reservation_id: reservation.id,
    p_survey_data: { panel_count: 1, base_count: 1, roof_type: 'CONCRETE', welding_required: false, support_beam: null }
  });

  const estimateId = crypto.randomUUID();
  await rpc(engineer, 'admin_save_business_estimate_v2', {
    p_reservation_id: reservation.id,
    p_labor: {
      id: crypto.randomUUID(), panel_count: 1, panel_installation_amount: contract.estimate.laborUsd,
      base_installation_amount: 0, roof_adjustment_percent: 0, roof_adjustment_amount: 0,
      backup_installation_power_kw: null, backup_installation_amount: 0, grounding_amount: 0,
      calculated_cost: contract.estimate.laborUsd, original_amount: contract.estimate.laborUsd, discount_amount: 0, final_amount: contract.estimate.laborUsd,
      policy_version: 'e2e-v1', created_by: engineerId
    },
    p_consumables: [{
      id: estimateId, product_id: fixtures.consumableProductId, description: 'E2E Cable Solar',
      quantity: 1, unit: 'rollo', estimated_unit_cost: contract.estimate.consumablesCup, notes: 'Previsión determinista'
    }],
    p_customer_materials: [],
    p_operation_key: `e2e-p0-business-estimate-web-${reservation.id}`,
    p_expected_version: 0
  });

  const exchangeRateAt = new Date(Date.now() + contract.clock.exchangeRateAtOffsetSeconds * 1000).toISOString();
  await rpc(engineer, 'save_reservation_quotation', {
    p_reservation_id: reservation.id,
    p_quotation_data: {
      schema_version: 1, reservation_id: reservation.id,
      labor_amount: contract.estimate.laborUsd.toFixed(2), labor_currency: 'USD',
      exchange_rate: contract.clock.cupPerUsd.toFixed(4), exchange_rate_at: exchangeRateAt,
      exchange_rate_source: 'DIRECTORIO_CUBANO',
      lines: [{ product_id: fixtures.consumableProductId, description: 'E2E Cable Solar', quantity: 1, unit: 'rollo', unit_price: contract.estimate.consumablesCup, currency: 'CUP', notes: '' }]
    },
    p_includes_breakdown: true,
    p_recipient: fixture.customerEmail
  });
  await rpc(engineer, 'admin_update_reservation_status', {
    p_reservation_id: reservation.id, p_status: 'in_progress'
  });
  await rpc(engineer, 'engineer_set_reservation_operator', {
    p_reservation_id: reservation.id, p_operator_id: operatorId, p_assigned: true
  });
  await rpc(operator, 'add_reservation_material', {
    p_reservation_id: reservation.id, p_product_id: fixtures.consumableProductId,
    p_quantity: 1, p_unit_cost: contract.estimate.consumablesCup, p_adjustment_type: 'none', p_adjustment_percent: 0,
    p_notes: 'Consumo real E2E'
  });

  const closeoutArgs = {
    p_operation_key: `e2e-p0-closeout-web-${reservation.id}`,
    p_reservation_id: reservation.id,
    p_labor_charge: contract.closeout.laborChargeUsd,
    p_other_charge: contract.closeout.otherChargeUsd,
    p_notes: 'Cierre E2E Web',
    p_confirm_materials: true,
    p_exchange_rate: contract.clock.cupPerUsd,
    p_exchange_rate_at: new Date(Date.now() + contract.clock.exchangeRateAtOffsetSeconds * 1000).toISOString(),
    p_exchange_rate_source: 'DIRECTORIO_CUBANO'
  };
  await rpc(engineer, 'close_reservation_job', closeoutArgs);
  await rpc(engineer, 'close_reservation_job', closeoutArgs);
  const { data: charge, error: chargeError } = await admin.from('financial_operations')
    .select('id,amount').eq('reservation_id', reservation.id)
    .eq('operation_type', 'customer_charge').single();
  if (chargeError) throw chargeError;

  await rpc(adminClient, 'record_customer_payment', {
    p_operation_key: `${contract.payments[0].operationKey}-web-${reservation.id}`,
    p_charge_operation_id: charge.id, p_amount: 30, p_description: 'Pago parcial E2E'
  });
  await rpc(adminClient, 'record_customer_payment', {
    p_operation_key: `${contract.payments[1].operationKey}-web-${reservation.id}`,
    p_charge_operation_id: charge.id, p_amount: 37.5, p_description: 'Pago final E2E'
  });
  await rpc(adminClient, 'record_customer_payment', {
    p_operation_key: `${contract.payments[1].operationKey}-web-${reservation.id}`,
    p_charge_operation_id: charge.id, p_amount: 37.5, p_description: 'Replay idempotente E2E'
  });

  await mkdir('artifacts/e2e', { recursive: true });
  await writeFile('artifacts/e2e/web-reservation-id.txt', reservation.id);
  execFileSync('node', ['e2e/support/collect-checkpoint.mjs', 'web', reservation.id], { env: process.env, stdio: 'inherit' });
  await page.goto(`/seguimiento?code=${trackingCode}`);
  await expect(page.locator('[data-status="completed"]')).toBeVisible();
});
