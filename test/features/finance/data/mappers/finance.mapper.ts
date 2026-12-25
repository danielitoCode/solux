import { describe, it, expect } from 'vitest';
import {
  mapEmployee,
  mapReservation,
  mapOperation,
  mapCharge,
  mapPayment,
  mapSummary
} from '$features/finance/data/mappers/finance.mapper';

describe('finance.mapper', () => {
  it('mapEmployee', () => {
    const e = mapEmployee({
      id: 'e1',
      full_name: 'Pedro',
      role_title: 'Técnico',
      email: null,
      phone: null,
      is_active: true,
      notes: ''
    });
    expect(e.fullName).toBe('Pedro');
    expect(e.roleTitle).toBe('Técnico');
    expect(e.isActive).toBe(true);
  });

  it('mapReservation (finance slice)', () => {
    const r = mapReservation({
      id: 'r1',
      tracking_code: 'SLX-1',
      customer_name: 'Ana',
      service_category: 'install',
      preferred_date: '2026-11-01',
      status: 'pending'
    });
    expect(r.trackingCode).toBe('SLX-1');
    expect(r.customerName).toBe('Ana');
  });

  it('mapOperation coerce amount', () => {
    const o = mapOperation({
      id: 'o1',
      operation_type: 'expense',
      amount: '25.5' as unknown as number,
      currency: 'USD',
      occurred_at: '2026-01-01',
      category: 'ops',
      description: 'x',
      status: 'posted',
      employee_id: null,
      reservation_id: null
    });
    expect(o.amount).toBe(25.5);
    expect(o.operationType).toBe('expense');
  });

  it('mapCharge y mapPayment', () => {
    const c = mapCharge({
      id: 'c1',
      amount: 100,
      currency: 'USD',
      occurred_at: '2026-01-01',
      description: 'cargo',
      reservation_id: 'r1'
    });
    expect(c.amount).toBe(100);
    expect(c.reservationId).toBe('r1');

    const p = mapPayment({ related_operation_id: 'o1', amount: 50, currency: 'CUP' });
    expect(p.relatedOperationId).toBe('o1');
    expect(p.amount).toBe(50);
    expect(p.currency).toBe('CUP');
  });

  it('mapSummary null y valores numéricos', () => {
    expect(mapSummary(null)).toEqual([]);
    const s = mapSummary([{ currency: 'USD',
      sales_gross: 1000,
      managed_sales_commission: 50,
      customer_cash_in: 800,
      customer_refunds: 0,
      operating_expenses: 100,
      inventory_purchases: 200,
      labor_accrued: 80,
      employee_cash_out: 40,
      estimated_cash_flow: 430,
      unpaid_customer_charges: 20
    }]);
    expect(s[0]?.currency).toBe('USD');
    expect(s[0]?.salesGross).toBe(1000);
    expect(s[0]?.estimatedCashFlow).toBe(430);
  });

  it('mantiene informes separados por moneda de origen', () => {
    const rows = mapSummary([
      { currency: 'CUP', sales_gross: 1200, managed_sales_commission: 0, customer_cash_in: 900, customer_refunds: 0, operating_expenses: 100, inventory_purchases: 200, labor_accrued: 0, employee_cash_out: 0, estimated_cash_flow: 800, unpaid_customer_charges: 300 },
      { currency: 'USD', sales_gross: 150, managed_sales_commission: 10, customer_cash_in: 100, customer_refunds: 5, operating_expenses: 20, inventory_purchases: 0, labor_accrued: 30, employee_cash_out: 10, estimated_cash_flow: 65, unpaid_customer_charges: 50 }
    ]);
    expect(rows).toHaveLength(2);
    expect(rows.map((row) => row.currency)).toEqual(['CUP', 'USD']);
    expect(rows[0]?.salesGross).toBe(1200);
    expect(rows[1]?.salesGross).toBe(150);
  });
});
