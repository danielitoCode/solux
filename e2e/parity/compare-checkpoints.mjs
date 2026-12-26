import { readFileSync } from 'node:fs';

const [webPath, androidPath] = process.argv.slice(2);
if (!webPath || !androidPath) {
  console.error('Usage: node e2e/parity/compare-checkpoints.mjs <web.json> <android.json>');
  process.exit(2);
}

const web = JSON.parse(readFileSync(webPath, 'utf8'));
const android = JSON.parse(readFileSync(androidPath, 'utf8'));
const required = ['contractVersion', 'fixtureSet', 'reservationId', 'status', 'assignedEngineerId', 'forecast', 'closeout', 'payments', 'assertions'];
for (const [platform, value] of [['web', web], ['android', android]]) {
  for (const key of required) {
    if (!(key in value)) throw new Error(`${platform} checkpoint missing required field: ${key}`);
  }
}
if (web.contractVersion !== android.contractVersion || web.fixtureSet !== android.fixtureSet) {
  throw new Error('Contract version or fixture set mismatch');
}

const comparable = value => ({
  contractVersion: value.contractVersion,
  fixtureSet: value.fixtureSet,
  reservationId: value.reservationId,
  status: value.status,
  assignedEngineerId: value.assignedEngineerId,
  forecast: value.forecast,
  closeout: value.closeout,
  payments: value.payments,
  assertions: value.assertions
});
const left = JSON.stringify(comparable(web));
const right = JSON.stringify(comparable(android));
if (left !== right) {
  console.error('Web/Android persisted-state mismatch');
  console.error(JSON.stringify({ web: comparable(web), android: comparable(android) }, null, 2));
  process.exit(1);
}
console.log('Web/Android persisted-state parity: PASS');
