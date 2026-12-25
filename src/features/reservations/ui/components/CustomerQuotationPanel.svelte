<script lang="ts">
  import { onMount } from 'svelte';
  import { supabase } from '$infrastructure/data/supabase-client';
  import { canPerformJobAction } from '$features/auth/ui/stores/auth.store.svelte';
  import { getFreshExchangeSnapshot, cupToUsd, usdToCup } from '$infrastructure/currency/exchange-rate.service';

  type QuotationLine = { product_id: string | null; description: string; quantity: number; unit: string; unit_price: number; currency: 'CUP'; notes: string };
  type QuotationData = { schema_version: number; reservation_id: string; labor_amount: string; labor_currency: 'USD'; exchange_rate: string; exchange_rate_at: string; exchange_rate_source: string; lines: QuotationLine[] };
  let { reservationId, customerEmail, status } = $props<{ reservationId: string; customerEmail: string; status: string }>();
  let lines = $state<QuotationLine[]>([]);
  let laborAmount = $state('0');
  let recipient = $state(customerEmail);
  let includesBreakdown = $state(true);
  let rate = $state<number | null>(null);
  let rateAt = $state('');
  let rateSource = $state('DIRECTORIO_CUBANO');
  let saved = $state(false);
  let loading = $state(true);
  let saving = $state(false);
  let error = $state('');
  let notice = $state('');
    let quotationExists = $state(false);
  let canWrite = $state(false);
  let canShare = $state(false);
  let permissionRequest = 0;

  const materialsCup = $derived(lines.reduce((sum, line) => sum + line.quantity * line.unit_price, 0));
  const materialsUsd = $derived(rate && rate > 0 ? cupToUsd(materialsCup, rate) : null);
  const laborUsd = $derived(Math.max(0, Number(laborAmount) || 0));
  const totalUsd = $derived(materialsUsd === null ? null : materialsUsd + laborUsd);
  const money = (value: number, currency: 'USD' | 'CUP') => new Intl.NumberFormat('es-CU', { style: 'currency', currency }).format(value);
  const editable = $derived(
    (status === 'pending' || status === 'confirmed') && canWrite
  );
  const shareable = $derived(editable && canShare);

  $effect(() => {
    const id = reservationId;
    const request = ++permissionRequest;
    canWrite = false;
    canShare = false;
    void Promise.all([
      canPerformJobAction('jobs.quotation.write', id),
      canPerformJobAction('jobs.quotation.share', id)
    ]).then(([writeAllowed, shareAllowed]) => {
      if (request !== permissionRequest) return;
      canWrite = writeAllowed;
      canShare = shareAllowed;
    });
  });

  async function load() {
    loading = true; error = '';
    try {
      const [existing, estimate] = await Promise.all([
        supabase.from('reservation_quotations').select('quotation_data,includes_breakdown,recipient,shared_at,last_shared_via,updated_at').eq('reservation_id', reservationId).maybeSingle(),
        supabase.rpc('admin_get_business_estimate', { p_reservation_id: reservationId })
      ]);
      if (existing.error) throw existing.error;
      if (estimate.error) throw estimate.error;
      const data = existing.data?.quotation_data as Partial<QuotationData> | null;
      const source = (estimate.data ?? {}) as {
        labor?: { final_amount?: number | string; finalAmount?: number | string };
        consumables?: Array<{ product_id?: string; id?: string; description?: string; product_name?: string; final_quantity?: number | string; quantity?: number | string; unit?: string; estimated_unit_cost?: number | string; unit_cost?: number | string; notes?: string }>;
      };
      if (data && Array.isArray(data.lines)) {
        lines = data.lines.map((line) => ({ ...line, quantity: Number(line.quantity), unit_price: Number(line.unit_price), currency: 'CUP' }));
        laborAmount = String(data.labor_amount ?? '0');
        recipient = existing.data?.recipient ?? customerEmail;
        includesBreakdown = Boolean(existing.data?.includes_breakdown);
        rate = Number(data.exchange_rate) || null;
        rateAt = data.exchange_rate_at ?? '';
        rateSource = data.exchange_rate_source ?? 'DIRECTORIO_CUBANO';
        quotationExists = true;
        saved = Boolean(rate && rateAt && rateSource);
      } else {
        lines = (source.consumables ?? []).map((line) => ({
          product_id: line.product_id ?? line.id ?? null,
          description: line.description ?? line.product_name ?? 'Consumible',
          quantity: Number(line.final_quantity ?? line.quantity ?? 0),
          unit: line.unit ?? 'unidad',
          unit_price: Number(line.estimated_unit_cost ?? line.unit_cost ?? 0),
          currency: 'CUP',
          notes: line.notes ?? ''
        }));
        laborAmount = String(source.labor?.final_amount ?? source.labor?.finalAmount ?? '0');
        quotationExists = false;
        saved = false;
        const fresh = await getFreshExchangeSnapshot();
        rate = fresh.rate; rateAt = fresh.at; rateSource = fresh.source;
      }
    } catch (e) {
      error = e instanceof Error ? e.message : 'No se pudo cargar previsión/cotización.';
    } finally { loading = false; }
  }

  function editLine(index: number, value: string) {
    const price = Number(value);
    if (!Number.isFinite(price) || price < 0 || !lines[index]) return;
    lines = lines.map((line, i) => i === index ? { ...line, unit_price: price } : line);
    saved = false;
  }

  async function save() {
    if (!editable || saving) return;
    const writeAllowed = await canPerformJobAction('jobs.quotation.write', reservationId);
    canWrite = writeAllowed;
    if (!writeAllowed || (status !== 'pending' && status !== 'confirmed')) {
      error = 'Permiso jobs.quotation.write vigente y estado pending/confirmed requeridos.';
      return;
    }
    const labor = Number(laborAmount);
    if (!Number.isFinite(labor) || labor < 0 || lines.some((line) => !Number.isFinite(line.quantity) || line.quantity < 0 || !Number.isFinite(line.unit_price) || line.unit_price < 0)) {
      error = 'Cantidades y precios deben ser cero o positivos.'; return;
    }
    saving = true; error = ''; notice = '';
    try {
      const fresh = await getFreshExchangeSnapshot();
      const quotation: QuotationData = {
        schema_version: 1, reservation_id: reservationId,
        labor_amount: labor.toFixed(2), labor_currency: 'USD',
        exchange_rate: fresh.rate.toFixed(4), exchange_rate_at: fresh.at,
        exchange_rate_source: fresh.source,
        lines: lines.map((line) => ({ ...line, quantity: line.quantity, unit_price: line.unit_price, currency: 'CUP' }))
      };
      const { error: saveError } = await supabase.rpc('save_reservation_quotation', {
        p_reservation_id: reservationId,
        p_quotation_data: quotation,
        p_includes_breakdown: includesBreakdown,
        p_recipient: recipient.trim() || null
      });
      if (saveError) throw saveError;
      rate = fresh.rate; rateAt = fresh.at; rateSource = fresh.source;
      saved = true; quotationExists = true;
      notice = 'Cotización preliminar guardada. No constituye factura ni cargo.';
    } catch (e) {
      error = e instanceof Error ? e.message : 'No se pudo guardar cotización.';
    } finally { saving = false; }
  }

  async function share(channel: 'email' | 'whatsapp') {
    if (!shareable) { error = 'Permiso jobs.quotation.share o estado pending/confirmed requerido.'; return; }
    const shareAllowed = await canPerformJobAction('jobs.quotation.share', reservationId);
    canShare = shareAllowed;
    if (!shareAllowed || (status !== 'pending' && status !== 'confirmed')) {
      error = 'Permiso jobs.quotation.share vigente y estado pending/confirmed requeridos.';
      return;
    }
    if (!saved || !quotationExists || rate === null || totalUsd === null) { error = 'Actualiza cotización y captura snapshot cambiario antes de compartir.'; return; }
    error = ''; notice = '';
    const subject = encodeURIComponent('Cotización preliminar SOLUX');
    const body = encodeURIComponent(`Cotización preliminar: ${totalUsd === null ? '—' : money(totalUsd, 'USD')} (equivalente ${money(usdToCup(totalUsd, rate), 'CUP')}). Tasa ${rate?.toFixed(4)} CUP/USD. Importe sujeto a cambios por consumo y condiciones técnicas.`);
    const target = channel === 'email'
      ? `mailto:${encodeURIComponent(recipient)}?subject=${subject}&body=${body}`
      : `https://wa.me/?text=${body}`;
    const shareWindow = window.open(target, '_blank');
    if (!shareWindow) { error = 'El navegador bloqueó la ventana de distribución.'; return; }
    try {
      const { error: shareError } = await supabase.rpc('record_reservation_quotation_share', {
        p_reservation_id: reservationId, p_channel: channel, p_recipient: recipient.trim() || null
      });
      if (shareError) throw shareError;
      notice = `Intento de distribución registrado: ${channel}. No confirma entrega.`;
    } catch (e) { error = e instanceof Error ? e.message : 'No se pudo registrar distribución.'; }
  }

  onMount(load);
</script>

<section class="quotation">
  <header><div><p class="eyebrow">Documento comercial</p><h3>Cotización preliminar</h3><p class="muted">Previsión económica. No es factura, cargo ni precio final.</p></div><button class="secondary" onclick={load} disabled={loading || saving}>Actualizar</button></header>
  {#if error}<p class="error" role="alert">{error}</p>{/if}
  {#if notice}<p class="notice" role="status">{notice}</p>{/if}
  {#if loading}<p class="muted">Cargando previsión…</p>
  {:else}
    <label>Destinatario<input type="text" bind:value={recipient} oninput={() => saved = false} disabled={!editable}/></label>
    <label>Mano de obra prevista (USD)<input type="number" min="0" step="0.01" bind:value={laborAmount} oninput={() => saved = false} disabled={!editable}/></label>
    <label class="check"><input type="checkbox" bind:checked={includesBreakdown} onchange={() => saved = false} disabled={!editable}/> Incluir desglose en documento</label>
    {#if includesBreakdown}
      <div class="table-wrap"><table><thead><tr><th>Consumible</th><th>Cantidad</th><th>Precio unitario (CUP)</th><th>Subtotal (CUP)</th><th>Equivalente USD</th></tr></thead><tbody>
        {#each lines as line, index}<tr><td>{line.description}<small>{line.notes}</small></td><td>{line.quantity} {line.unit}</td><td><input type="number" min="0" step="0.01" value={String(line.unit_price)} oninput={(event) => editLine(index, event.currentTarget.value)} disabled={!editable}/></td><td>{money(line.quantity * line.unit_price, 'CUP')}</td><td>{rate ? money(cupToUsd(line.quantity * line.unit_price, rate), 'USD') : '—'}</td></tr>{/each}
      </tbody></table></div>
    {/if}
    <div class="totals"><article><span>Materiales</span><strong>{money(materialsCup, 'CUP')}</strong><small>{materialsUsd === null ? '—' : money(materialsUsd, 'USD')}</small></article><article><span>Mano de obra</span><strong>{money(laborUsd, 'USD')}</strong></article><article><span>Total previsto</span><strong>{totalUsd === null ? '—' : money(totalUsd, 'USD')}</strong><small>Equivalente {totalUsd === null || rate === null ? '—' : money(usdToCup(totalUsd, rate), 'CUP')}</small></article></div>
    <p class="muted">Tasa: {rate?.toFixed(4) ?? 'No disponible'} CUP/USD · {rateAt ? new Date(rateAt).toLocaleString('es-CU', { timeZone: 'America/Havana' }) : 'sin snapshot'} · {rateSource}. La tasa se actualiza al guardar.</p>
    <p class="muted">El importe final puede variar por demanda, consumo real, comportamiento de materiales, montaje, condiciones detectadas, exigencias técnicas y tasa vigente al cierre. La previsión no genera deuda ni compromiso de cobro.</p>
    {#if editable}<button onclick={save} disabled={saving}>{saving ? 'Guardando…' : quotationExists ? 'Actualizar cotización' : 'Guardar cotización'}</button>{/if}
    <div class="actions"><button class="secondary" onclick={() => window.print()} disabled={!saved}>Imprimir</button><button class="secondary" onclick={() => share('email')} disabled={!saved || !shareable}>Email</button><button class="secondary" onclick={() => share('whatsapp')} disabled={!saved || !shareable}>WhatsApp</button></div>
  {/if}
</section>

<style>
.quotation{border:1px solid var(--color-border);border-radius:14px;padding:18px;margin:0 28px 24px;background:var(--color-surface);color:var(--color-text)}header{display:flex;justify-content:space-between;gap:12px;align-items:flex-start;margin-bottom:14px}h3{margin:3px 0;font-size:18px}.eyebrow{margin:0;color:var(--color-primary);font-size:10px;font-weight:800;letter-spacing:.12em;text-transform:uppercase}.muted,small{color:var(--color-muted);font-size:12px;line-height:1.5}.error,.notice{padding:10px;border-radius:8px;font-size:12px}.error{background:#fee2e2;color:#991b1b}.notice{background:#dcfce7;color:#166534}label{display:grid;gap:6px;margin:12px 0;font-size:12px;font-weight:700}input{min-width:0;padding:9px;border:1px solid var(--color-border);border-radius:8px;background:var(--color-background);color:var(--color-text)}.check{display:flex;align-items:center;gap:8px}.check input{width:auto}.table-wrap{overflow:auto;margin:12px 0}table{width:100%;border-collapse:collapse}th,td{text-align:left;padding:9px;border-bottom:1px solid var(--color-border);font-size:12px;white-space:nowrap}td small{display:block;white-space:normal}td input{width:110px}.totals{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:10px;margin:14px 0}.totals article{display:flex;flex-direction:column;gap:6px;padding:12px;border:1px solid var(--color-border);border-radius:10px}.totals span{font-size:11px;color:var(--color-muted)}.actions{display:flex;gap:8px;flex-wrap:wrap;margin-top:10px}button{border:0;border-radius:8px;padding:10px 14px;background:var(--color-primary);color:white;font-weight:700;cursor:pointer}.secondary{background:var(--color-surface-2);color:var(--color-text);border:1px solid var(--color-border)}button:disabled{opacity:.5}@media(max-width:700px){.totals{grid-template-columns:1fr}}
@media print{:global(body *){visibility:hidden!important}.quotation,.quotation *{visibility:visible!important}.quotation{position:absolute;inset:0;width:100%;margin:0;border:0;background:#fff!important;color:#111!important}.quotation button,.quotation header button{display:none!important}}
</style>
