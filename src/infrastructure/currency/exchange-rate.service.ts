export const EXCHANGE_SOURCE = 'DIRECTORIO_CUBANO' as const;
export const EXCHANGE_ENDPOINT = 'https://widgets.directoriocubano.info/api/tasas';
export const EXCHANGE_MAX_AGE_MS = 24 * 60 * 60 * 1000;
export const EXCHANGE_TIME_ZONE = 'America/Havana';

export type ExchangeSnapshot = {
  rate: number;
  at: string;
  source: typeof EXCHANGE_SOURCE;
};

type ProviderPayload = {
  ok?: boolean;
  fecha?: string;
  hora?: string;
  actualizado?: string;
  tasas?: Record<string, { CUP?: number | string } | undefined>;
};

let cachedSnapshot: ExchangeSnapshot | null = null;

function partsInHavana(date: Date) {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: EXCHANGE_TIME_ZONE,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hourCycle: 'h23'
  }).formatToParts(date);
  return Object.fromEntries(parts.map((part) => [part.type, part.value]));
}

export function normalizeProviderTimestamp(value: string): string {
  const raw = value.trim();
  if (!raw) throw new Error('La fuente no informó fecha de actualización.');
  const explicitZone = /(?:Z|[+-]\\d{2}:?\\d{2})$/i.test(raw);
  const normalized = raw.includes(' ') && !raw.includes('T') ? raw.replace(' ', 'T') : raw;
  if (explicitZone) {
    const timestamp = Date.parse(normalized);
    if (!Number.isFinite(timestamp)) throw new Error('Fecha de tasa inválida.');
    return new Date(timestamp).toISOString();
  }

  const match = /^(\\d{4})-(\\d{2})-(\\d{2})T(\\d{2}):(\\d{2})(?::(\\d{2})(?:\\.(\\d{1,3}))?)?$/.exec(normalized);
  if (!match) throw new Error('Fecha local de tasa inválida; se esperaba fecha y hora de Cuba.');
  const target = match.slice(1).map((part, index) => Number(part ?? (index === 5 ? '0' : '0')));
  const [year, month, day, hour, minute, second = 0] = target;
  const millisecond = Number((match[7] ?? '').padEnd(3, '0') || 0);
  const targetUtc = Date.UTC(year, month - 1, day, hour, minute, second, millisecond);
  let candidate = targetUtc;
  for (let attempt = 0; attempt < 4; attempt += 1) {
    const local = partsInHavana(new Date(candidate));
    const observedUtc = Date.UTC(
      Number(local.year), Number(local.month) - 1, Number(local.day),
      Number(local.hour), Number(local.minute), Number(local.second), new Date(candidate).getUTCMilliseconds()
    );
    candidate += targetUtc - observedUtc;
  }
  const finalParts = partsInHavana(new Date(candidate));
  if (
    Number(finalParts.year) !== year || Number(finalParts.month) !== month ||
    Number(finalParts.day) !== day || Number(finalParts.hour) !== hour ||
    Number(finalParts.minute) !== minute || Number(finalParts.second) !== second || new Date(candidate).getUTCMilliseconds() !== millisecond
  ) throw new Error('Fecha local inexistente en zona horaria America/Havana.');
  return new Date(candidate).toISOString();
}

export function validateExchangeSnapshot(snapshot: ExchangeSnapshot, now = Date.now()): ExchangeSnapshot {
  if (!Number.isFinite(snapshot.rate) || snapshot.rate <= 0) throw new Error('La tasa USD/CUP debe ser positiva.');
  if (snapshot.source !== EXCHANGE_SOURCE) throw new Error('Fuente cambiaria no permitida.');
  const timestamp = Date.parse(snapshot.at);
  if (!Number.isFinite(timestamp)) throw new Error('Fecha de tasa inválida.');
  if (timestamp > now) throw new Error('La tasa cambiaria tiene fecha futura.');
  if (now - timestamp > EXCHANGE_MAX_AGE_MS) throw new Error('La tasa USD/CUP no es vigente (máximo 24 horas).');
  return snapshot;
}

export function parseExchangePayload(payload: ProviderPayload, now = Date.now()): ExchangeSnapshot {
  const usd = Number(payload.tasas?.USD?.CUP);
  const eur = Number(payload.tasas?.EUR?.CUP);
  if (!payload.ok || !Number.isFinite(usd) || usd <= 0 || !Number.isFinite(eur) || eur <= 0) {
    throw new Error('No se pudieron obtener las tasas USD/CUP y EUR/CUP.');
  }
  const timestamp = payload.actualizado?.trim() ||
    (payload.fecha && payload.hora ? `${payload.fecha}T${payload.hora}` : '');
  return validateExchangeSnapshot({
    rate: usd,
    at: normalizeProviderTimestamp(timestamp),
    source: EXCHANGE_SOURCE
  }, now);
}

export async function getFreshExchangeSnapshot(
  fetcher: typeof fetch = fetch,
  now = Date.now()
): Promise<ExchangeSnapshot> {
  const response = await fetcher(EXCHANGE_ENDPOINT, { cache: 'no-store' });
  if (!response.ok) throw new Error(`directorioCubano respondió ${response.status}`);
  const snapshot = parseExchangePayload(await response.json() as ProviderPayload, now);
  cachedSnapshot = snapshot;
  return snapshot;
}

export function getCachedExchangeSnapshot(): ExchangeSnapshot | null {
  return cachedSnapshot;
}

export function cupToUsd(amountCup: number, rate: number): number {
  if (!Number.isFinite(amountCup) || !Number.isFinite(rate) || rate <= 0) throw new Error('Importe o tasa inválidos.');
  return Math.round((amountCup / rate + Number.EPSILON) * 100) / 100;
}

export function usdToCup(amountUsd: number, rate: number): number {
  if (!Number.isFinite(amountUsd) || !Number.isFinite(rate) || rate <= 0) throw new Error('Importe o tasa inválidos.');
  return Math.round((amountUsd * rate + Number.EPSILON) * 100) / 100;
}
