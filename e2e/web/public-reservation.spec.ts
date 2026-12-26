import { expect, test } from '@playwright/test';
import { readFileSync } from 'node:fs';
const contract = JSON.parse(readFileSync('e2e/contracts/reservation-lifecycle.v1.json', 'utf8'));

test('cliente crea reserva pública y recibe código de tracking', async ({ page }) => {
  const reservation = contract.reservation;
  await page.goto('/reservas');

  await page.getByLabel('Fecha preferida').fill(reservation.preferredDate);
  await page.getByLabel('Nombre completo').fill(reservation.customerName);
  await page.getByLabel('Correo').fill(reservation.customerEmail);
  await page.getByLabel('Teléfono / WhatsApp').fill(reservation.customerPhone);
  await page.getByLabel('Zona / dirección aproximada').fill(reservation.address);
  await page.getByLabel('Franja horaria').selectOption(reservation.preferredTimeSlot);
  await page.getByRole('button', { name: /Solicitar visita técnica/ }).click();

  await expect(page.getByRole('heading', { name: 'Solicitud registrada' })).toBeVisible();
  const code = page.locator('.code-value');
  await expect(code).toBeVisible();
  await expect(code).toContainText(/^SLX-[A-F0-9]{8}$/);

  const trackingLink = page.getByRole('link', { name: 'Ver seguimiento' });
  await expect(trackingLink).toHaveAttribute('href', /^\/seguimiento\?code=SLX-/);
  await trackingLink.click();
  await expect(page).toHaveURL(/\/seguimiento\?code=SLX-/);
});
