import { readFileSync } from 'node:fs';

const [webPath, androidPath] = process.argv.slice(2);
if (!webPath || !androidPath) {
  console.error('Usage: node e2e/parity/compare-checkpoints.mjs <web.json> <android.json>');
  process.exit(2);
}

const web = JSON.parse(readFileSync(webPath, 'utf8'));
const android = JSON.parse(readFileSync(androidPath, 'utf8'));
const required = ['contractVersion', 'fixtureSet', 'reservationId', 'status', 'assignedEngineerId', 'assignedOperatorId', 'survey', 'forecast', 'quotation', 'materials', 'closeout', 'payments', 'assertions'];
for (const [platform, value] of [['web', web], ['android', android]]) {
  for (const key of required) {
    if (!(key in value)) throw new Error(`${platform} checkpoint missing required field: ${key}`);
  }
  const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
  if (typeof value.reservationId !== 'string' || !uuid.test(value.reservationId)) {
    throw new Error(`${platform} checkpoint reservationId must be a valid UUID`);
  }
  for (const key of ['assignedEngineerId', 'assignedOperatorId']) {
    if (typeof value[key] !== 'string' || !uuid.test(value[key])) {
      throw new Error(`${platform} checkpoint ${key} must be a valid UUID`);
    }
  }
}
if (web.contractVersion !== android.contractVersion || web.fixtureSet !== android.fixtureSet) {
  throw new Error('Contract version or fixture set mismatch');
}

const canonical = value => {
  if (Array.isArray(value)) return value.map(canonical);
  if (value && typeof value === 'object') {
    return Object.fromEntries(Object.keys(value).sort().map(key => [key, canonical(value[key])]));
  }
  return value;
};
const comparable = value => canonical({
  contractVersion: value.contractVersion,
  fixtureSet: value.fixtureSet,
  status: value.status,
  assignedEngineerId: value.assignedEngineerId,
  assignedOperatorId: value.assignedOperatorId,
  survey: value.survey,
  forecast: value.forecast,
  quotation: {
    materialsCup: value.quotation.materialsCup,
    laborUsd: value.quotation.laborUsd,
    totalUsd: value.quotation.totalUsd,
    exchangeRate: value.quotation.exchangeRate,
    exchangeRateSource: value.quotation.exchangeRateSource
  },
  materials: value.materials,
  closeout: {
    totalChargeUsd: value.closeout.totalChargeUsd,
    exchangeRate: value.closeout.exchangeRate,
    exchangeRateSource: value.closeout.exchangeRateSource,
    customerChargeCount: value.closeout.customerChargeCount,
    closeoutCount: value.closeout.closeoutCount
  },
  payments: value.payments,
  assertions: value.assertions
});
if (JSON.stringify(comparable(web)) !== JSON.stringify(comparable(android))) {
  console.error('Web/Android persisted-state mismatch (reservation UUIDs intentionally platform-specific)');
  console.error(JSON.stringify({ web: comparable(web), android: comparable(android) }, null, 2));
  process.exit(1);
}
console.log('Web/Android persisted-state parity: PASS');
