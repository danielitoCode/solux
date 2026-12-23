import { beforeEach, describe, expect, it, vi } from 'vitest';
import {
  cupToUsd,
  getCachedExchangeSnapshot,
  getFreshExchangeSnapshot,
  normalizeProviderTimestamp,
  parseExchangePayload,
  usdToCup,
  validateExchangeSnapshot
} from '$infrastructure/currency/exchange-rate.service';

const NOW = Date.parse('2026-12-23T17:00:00.000Z');
const payload = (updated = '2026-12-23 11:00:00') => ({
  ok: true,
  fecha: '2026-12-23',
  hora: '11:00:00',
  actualizado: updated,
  tasas: { USD: { CUP: 500 }, EUR: { CUP: 550 } }
});

describe('exchange-rate.service', () => {
  beforeEach(() => vi.stubGlobal('fetch', vi.fn()));

  it('interpreta fecha local del proveedor en America/Havana', () => {
    expect(normalizeProviderTimestamp('2026-12-23 11:00:00', NOW))
      .toBe('2026-12-23T16:00:00.000Z');
  });

  it('preserva el instante cuando proveedor incluye offset explícito', () => {
    expect(normalizeProviderTimestamp('2026-07-23T11:00:00-04:00', NOW))
      .toBe('2026-07-23T15:00:00.000Z');
  });

  it('aplica horario de verano de Cuba y conserva milisegundos', () => {
    expect(normalizeProviderTimestamp('2026-07-23T11:00:00.250'))
      .toBe('2026-07-23T15:00:00.250Z');
  });

  it('rechaza horas inexistentes por cambio horario', () => {
    expect(() => normalizeProviderTimestamp('2026-03-08T00:30:00')).toThrow('America/Havana');
  });

  it('rechaza fecha local inválida y fecha futura', () => {
    expect(() => normalizeProviderTimestamp('fecha inválida', NOW)).toThrow('Fecha local');
    expect(() => validateExchangeSnapshot({
      rate: 500, at: '2026-12-24T00:00:00.000Z', source: 'DIRECTORIO_CUBANO'
    }, NOW)).toThrow('futura');
  });

  it('rechaza tasa antigua, cero, negativa o fuente distinta', () => {
    expect(() => parseExchangePayload(payload('2026-12-21 10:00:00'), NOW)).toThrow('24 horas');
    expect(() => parseExchangePayload({ ...payload(), tasas: { USD: { CUP: 0 }, EUR: { CUP: 550 } } }, NOW)).toThrow('positivas');
    expect(() => validateExchangeSnapshot({ rate: -1, at: new Date(NOW).toISOString(), source: 'OTHER' as never }, NOW)).toThrow('positiva');
  });

  it('requiere ambas tasas y respuesta correcta', () => {
    expect(() => parseExchangePayload({ ...payload(), ok: false }, NOW)).toThrow();
    expect(() => parseExchangePayload({ ...payload(), tasas: { USD: { CUP: 500 } } }, NOW)).toThrow();
  });

  it('convierte y redondea CUP/USD a dos decimales', () => {
    expect(cupToUsd(1000, 500)).toBe(2);
    expect(usdToCup(2.345, 500)).toBe(1172.5);
    expect(() => cupToUsd(1, 0)).toThrow('inválidos');
  });

  it('consulta HTTP y mantiene caché informativa sin usarla como tasa fresca', async () => {
    const fetcher = vi.fn().mockResolvedValue({
      ok: true,
      json: async () => payload()
    });
    const fresh = await getFreshExchangeSnapshot(fetcher, NOW);
    expect(fresh.rate).toBe(500);
    expect(getCachedExchangeSnapshot()).toEqual(fresh);
    await expect(getFreshExchangeSnapshot(vi.fn().mockResolvedValue({
      ok: false, status: 503
    }) as unknown as typeof fetch, NOW)).rejects.toThrow('503');
  });
});
