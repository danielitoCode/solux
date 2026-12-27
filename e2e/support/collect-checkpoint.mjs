import { createClient } from '@supabase/supabase-js';
import { mkdir, writeFile } from 'node:fs/promises';

const [platform, reservationId, outputPath = `artifacts/e2e/${platform}-checkpoint.json`] = process.argv.slice(2);
const url = process.env.API_URL ?? process.env.SUPABASE_URL;
const serviceKey = process.env.SERVICE_ROLE_KEY ?? process.env.SUPABASE_SERVICE_ROLE_KEY;
if (!['web', 'android'].includes(platform) || !reservationId || !url || !serviceKey) {
  throw new Error('Usage: node e2e/support/collect-checkpoint.mjs <web|android> <reservation-uuid> [output.json]; local Supabase service credentials required');
}
const db = createClient(url, serviceKey, { auth: { persistSession: false, autoRefreshToken: false } });
async function one(table, columns = '*') {
  const { data, error } = await db.from(table).select(columns).eq('reservation_id', reservationId);
  if (error) throw new Error(`${table}: ${error.message}`);
  return data ?? [];
}
async function requiredOne(table, columns = '*') {
  const rows = await one(table, columns);
  if (rows.length !== 1) throw new Error(`${table}: expected exactly one row, found ${rows.length}`);
  return rows[0];
}

const reservationResult = await db.from('reservations').select('*').eq('id', reservationId).single();
if (reservationResult.error) throw reservationResult.error;
const reservation = reservationResult.data;
const { data: activeAssignments, error: assignmentError } = await db.from('reservation_operators')
  .select('operator_id').eq('reservation_id', reservationId).is('removed_at', null);
if (assignmentError) throw assignmentError;
const survey = await requiredOne('reservation_technical_surveys');
const laborRows = await one('labor_estimates');
const estimateRows = await one('reservation_consumable_estimates');
const quotation = await requiredOne('reservation_quotations');
const materials = await one('reservation_materials');
const closeoutRowsCount = (await one('job_closeouts')).length;
const closeout = await requiredOne('job_closeouts');
const operations = await one('financial_operations');
const chargeRows = operations.filter(row => row.operation_type === 'customer_charge' && row.status === 'posted');
const paymentRows = operations.filter(row => row.operation_type === 'customer_payment' && row.status === 'posted');
const quotationData = quotation.quotation_data ?? {};
const quotationLines = Array.isArray(quotationData.lines) ? quotationData.lines : [];
const forecastCup = estimateRows.reduce((sum, row) => sum + Number(row.quantity) * Number(row.estimated_unit_cost), 0);
const quotationMaterialsCup = quotationLines.reduce((sum, row) => sum + Number(row.quantity) * Number(row.unit_price), 0);
const laborUsd = Number(laborRows[0]?.final_amount ?? quotationData.labor_amount ?? 0);
const paidUsd = paymentRows.reduce((sum, row) => sum + Number(row.amount), 0);
const totalChargeUsd = Number(closeout.total_charge);
const checkpoint = {
  contractVersion: 1,
  fixtureSet: 'solux-p0-reservation-payment-v1',
  platform,
  reservationId,
  status: reservation.status,
  assignedEngineerId: reservation.assigned_to,
  assignedOperatorId: activeAssignments?.[0]?.operator_id ?? null,
  survey: survey.survey_data,
  forecast: {
    consumablesCup: Number(forecastCup.toFixed(2)),
    laborUsd: Number(laborUsd.toFixed(2)),
    totalUsd: Number((forecastCup / Number(quotationData.exchange_rate) + laborUsd).toFixed(2)),
    exchangeRate: Number(quotationData.exchange_rate)
  },
  quotation: {
    materialsCup: Number(quotationMaterialsCup.toFixed(2)),
    laborUsd: Number(Number(quotationData.labor_amount).toFixed(2)),
    totalUsd: Number((quotationMaterialsCup / Number(quotationData.exchange_rate) + Number(quotationData.labor_amount)).toFixed(2)),
    exchangeRate: Number(quotationData.exchange_rate),
    exchangeRateSource: quotationData.exchange_rate_source,
    exchangeRateAt: quotationData.exchange_rate_at
  },
  materials: {
    count: materials.length,
    quantity: Number(materials.reduce((sum, row) => sum + Number(row.quantity), 0).toFixed(3)),
    costCup: Number(materials.reduce((sum, row) => sum + Number(row.quantity) * Number(row.unit_cost), 0).toFixed(2))
  },
  closeout: {
    totalChargeUsd: Number(totalChargeUsd.toFixed(2)),
    exchangeRate: Number(closeout.exchange_rate),
    exchangeRateAt: closeout.exchange_rate_at,
    exchangeRateSource: closeout.exchange_rate_source,
    customerChargeCount: chargeRows.length,
    closeoutCount: 1
  },
  payments: {
    count: paymentRows.length,
    paidUsd: Number(paidUsd.toFixed(2)),
    balanceUsd: Number((totalChargeUsd - paidUsd).toFixed(2))
  },
  assertions: {
    closeoutCreatedPayment: paymentRows.some(row => row.created_at <= closeout.closed_at),
    closeoutReplay: closeout.reservation_id === reservationId && closeoutRowsCount === 1,
    idempotentReplay: new Set(paymentRows.map(row => row.operation_key)).size === paymentRows.length
  }
};
if (reservation.status !== 'completed') throw new Error(`Expected completed, got ${reservation.status}`);
if (chargeRows.length !== 1 || paymentRows.length !== 2 || materials.length < 1) {
  throw new Error('Persisted lifecycle cardinality invariant failed');
}
if (checkpoint.assertions.closeoutCreatedPayment) {
  throw new Error('Payment timestamp predates or equals closeout; cannot prove closeout/payment separation');
}
if (!checkpoint.assertions.idempotentReplay) throw new Error('Payment idempotency replay duplicated or missing operation');
if (!checkpoint.assertions.closeoutReplay) throw new Error('Closeout replay must leave exactly one persisted closeout');
const near = (actual, expected, field) => {
  if (Math.abs(Number(actual) - expected) > 0.01) throw new Error(`${field}: expected ${expected}, persisted ${actual}`);
};
near(checkpoint.forecast.consumablesCup, 800, 'forecast.consumablesCup');
near(checkpoint.forecast.laborUsd, 50, 'forecast.laborUsd');
near(checkpoint.forecast.totalUsd, 52, 'forecast.totalUsd');
near(checkpoint.forecast.exchangeRate, 400, 'forecast.exchangeRate');
near(checkpoint.quotation.totalUsd, 52, 'quotation.totalUsd');
near(checkpoint.quotation.exchangeRate, 400, 'quotation.exchangeRate');
near(checkpoint.materials.costCup, 800, 'materials.costCup');
near(checkpoint.closeout.totalChargeUsd, 67.5, 'closeout.totalChargeUsd');
near(checkpoint.closeout.exchangeRate, 400, 'closeout.exchangeRate');
near(checkpoint.closeout.customerChargeCount, 1, 'closeout.customerChargeCount');
near(checkpoint.closeout.closeoutCount, 1, 'closeout.closeoutCount');
near(checkpoint.payments.count, 2, 'payments.count');
near(checkpoint.payments.paidUsd, 67.5, 'payments.paidUsd');
near(checkpoint.payments.balanceUsd, 0, 'payments.balanceUsd');
if (!checkpoint.assignedEngineerId || !checkpoint.assignedOperatorId) throw new Error('Engineer and Operator assignments must persist');
if (checkpoint.quotation.exchangeRateSource !== 'DIRECTORIO_CUBANO') throw new Error('Quotation FX source mismatch');
if (checkpoint.closeout.exchangeRateSource !== 'DIRECTORIO_CUBANO') throw new Error('Closeout FX source mismatch');
const quotationSnapshotAt = Date.parse(checkpoint.quotation.exchangeRateAt);
const closeoutSnapshotAt = Date.parse(checkpoint.closeout.exchangeRateAt);
const now = Date.now();
if (!Number.isFinite(quotationSnapshotAt) || !Number.isFinite(closeoutSnapshotAt) || quotationSnapshotAt > now || closeoutSnapshotAt > now || now - quotationSnapshotAt > 24 * 60 * 60 * 1000 || now - closeoutSnapshotAt > 24 * 60 * 60 * 1000 || closeoutSnapshotAt <= quotationSnapshotAt) {
  throw new Error('Quotation and closeout must persist separate, fresh, chronological FX snapshots');
}
if (Number(survey.survey_data.panel_count) !== 1) throw new Error('Technical survey fixture mismatch');
await mkdir('artifacts/e2e', { recursive: true });
await writeFile(outputPath, JSON.stringify(checkpoint, null, 2));
console.log(`Persisted ${platform} checkpoint: ${outputPath}`);
