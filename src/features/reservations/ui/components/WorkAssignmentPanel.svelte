<script lang="ts">
  import { onMount } from 'svelte';
  import { canPerformJobAction, getAuthUser } from '$features/auth/ui/stores/auth.store.svelte';
  import { supabase } from '$infrastructure/data/supabase-client';

  type OperationalUser = {
    id: string;
    full_name: string;
    email: string;
    operational_role: string;
  };
  type AssignmentEvent = {
    event_id: string;
    event_type: string;
    target_user_id: string;
    target_name: string;
    target_role: string | null;
    actor_id: string;
    actor_name: string;
    created_at: string;
  };

  let {
    reservationId,
    assignedTo,
    status,
    onChanged
  } = $props<{
    reservationId: string;
    assignedTo: string | null;
    status: string;
    onChanged?: () => void;
  }>();

  const user = $derived(getAuthUser());
  const isAdmin = $derived(user?.role === 'admin');
  const isEngineer = $derived(user?.operationalRole === 'engineer');
  const isResponsibleEngineer = $derived(isEngineer && user?.id === assignedTo);
  const terminal = $derived(status === 'completed' || status === 'cancelled');
  let hasAssignmentPermission = $state(false);
  const canManage = $derived(
    !terminal && hasAssignmentPermission && (isAdmin || isResponsibleEngineer)
  );

  let engineers = $state<OperationalUser[]>([]);
  let operators = $state<OperationalUser[]>([]);
  let events = $state<AssignmentEvent[]>([]);
  let activeOperators = $state<OperationalUser[]>([]);
  let selectedEngineerId = $state('');
  let selectedOperatorId = $state('');
  let loading = $state(true);
  let saving = $state(false);
  let error = $state('');
  let loadRequest = 0;

  $effect(() => {
    selectedEngineerId = assignedTo ?? '';
  });

  async function load() {
    const request = ++loadRequest;
    const currentReservationId = reservationId;
    loading = true;
    hasAssignmentPermission = false;
    error = '';
    try {
      const allowed = await canPerformJobAction(
        isAdmin ? 'jobs.assign_engineer' : 'jobs.assign_operators',
        isAdmin ? null : currentReservationId
      );
      if (request !== loadRequest) return;
      hasAssignmentPermission = allowed;
      if (!allowed || terminal || (!isAdmin && !isResponsibleEngineer)) return;
      const [historyResult, engineersResult, operatorsResult] = await Promise.all([
        supabase.rpc('get_reservation_work_assignments', {
          p_reservation_id: reservationId
        }),
        isAdmin
          ? supabase.rpc('list_operational_users', { p_operational_role: 'engineer' })
          : Promise.resolve({ data: [], error: null }),
        isAdmin || isResponsibleEngineer
          ? supabase.rpc('list_operational_users', { p_operational_role: 'operator' })
          : Promise.resolve({ data: [], error: null })
      ]);
      if (request !== loadRequest) return;
      if (historyResult.error) throw historyResult.error;
      if (engineersResult.error) throw engineersResult.error;
      if (operatorsResult.error) throw operatorsResult.error;

      events = (historyResult.data ?? []) as AssignmentEvent[];
      engineers = (engineersResult.data ?? []) as OperationalUser[];
      operators = (operatorsResult.data ?? []) as OperationalUser[];

      const activeIds = new Set<string>();
      [...events].sort((a, b) => a.created_at.localeCompare(b.created_at)).forEach((event) => {
        if (event.event_type === 'operator_assigned') activeIds.add(event.target_user_id);
        if (event.event_type === 'operator_removed') activeIds.delete(event.target_user_id);
      });
      activeOperators = operators.filter((operator) => activeIds.has(operator.id));
    } catch (e) {
      if (request === loadRequest) {
        hasAssignmentPermission = false;
        error = e instanceof Error ? e.message : 'No se pudieron cargar asignaciones';
      }
    } finally {
      if (request === loadRequest) loading = false;
    }
  }

  async function assignEngineer() {
    if (!isAdmin || !hasAssignmentPermission || terminal || saving) return;
    saving = true;
    error = '';
    try {
      const { error: rpcError } = await supabase.rpc('admin_assign_reservation_engineer', {
        p_reservation_id: reservationId,
        p_engineer_id: selectedEngineerId || null
      });
      if (rpcError) throw rpcError;
      await load();
      onChanged?.();
    } catch (e) {
      error = e instanceof Error ? e.message : 'No se pudo asignar Ingeniero';
    } finally {
      saving = false;
    }
  }

  async function setOperator(operatorId: string, assigned: boolean) {
    if (!isResponsibleEngineer || !hasAssignmentPermission || terminal || saving) return;
    saving = true;
    error = '';
    try {
      const { error: rpcError } = await supabase.rpc('engineer_set_reservation_operator', {
        p_reservation_id: reservationId,
        p_operator_id: operatorId,
        p_assigned: assigned
      });
      if (rpcError) throw rpcError;
      selectedOperatorId = '';
      await load();
      onChanged?.();
    } catch (e) {
      error = e instanceof Error ? e.message : 'No se pudo actualizar operador';
    } finally {
      saving = false;
    }
  }

  function eventLabel(eventType: string) {
    switch (eventType) {
      case 'engineer_assigned': return 'Ingeniero asignado';
      case 'engineer_removed': return 'Ingeniero retirado';
      case 'operator_assigned': return 'Operador asignado';
      case 'operator_removed': return 'Operador retirado';
      default: return eventType;
    }
  }

  $effect(() => {
    reservationId;
    assignedTo;
    status;
    user?.id;
    user?.role;
    user?.operationalRole;
    void load();
    return () => { loadRequest += 1; };
  });
</script>

{#if loading || canManage || error}
  <section class="assignment-panel">
    <header>
      <div>
        <p class="eyebrow">Responsables</p>
        <h3>Asignaciones del trabajo</h3>
      </div>
      <button type="button" class="secondary" onclick={load} disabled={loading || saving}>Actualizar</button>
    </header>

    {#if error}<p class="error" role="alert">{error}</p>{/if}
    {#if loading}
      <p class="muted">Cargando asignaciones…</p>
    {:else if !hasAssignmentPermission || terminal}
      <p class="muted">Sin permiso vigente para modificar asignaciones.</p>
    {:else if isAdmin}
      <label>
        Ingeniero responsable
        <select bind:value={selectedEngineerId} disabled={saving}>
          <option value="">Sin asignar</option>
          {#each engineers as engineer (engineer.id)}
            <option value={engineer.id}>{engineer.full_name} · {engineer.email}</option>
          {/each}
        </select>
      </label>
      <button type="button" class="primary" onclick={assignEngineer} disabled={saving || selectedEngineerId === (assignedTo ?? '')}>
        {saving ? 'Guardando…' : 'Guardar Ingeniero'}
      </button>
      <div class="operator-list">
        <strong>Operadores asignados</strong>
        {#if activeOperators.length === 0}
          <p class="muted">Sin operadores asignados.</p>
        {:else}
          {#each activeOperators as operator (operator.id)}
            <p>{operator.full_name}</p>
          {/each}
        {/if}
      </div>
    {:else}
      <div class="operator-list">
        <strong>Operadores asignados</strong>
        {#if activeOperators.length === 0}
          <p class="muted">Sin operadores asignados.</p>
        {:else}
          {#each activeOperators as operator (operator.id)}
            <div class="operator-row">
              <span>{operator.full_name}</span>
              <button type="button" class="remove" onclick={() => setOperator(operator.id, false)} disabled={saving}>
                Retirar
              </button>
            </div>
          {/each}
        {/if}
      </div>
      <label>
        Añadir operador
        <select bind:value={selectedOperatorId} disabled={saving}>
          <option value="">Seleccionar operador…</option>
          {#each operators.filter((operator) => !activeOperators.some((active) => active.id === operator.id)) as operator (operator.id)}
            <option value={operator.id}>{operator.full_name} · {operator.email}</option>
          {/each}
        </select>
      </label>
      <button
        type="button"
        class="primary"
        onclick={() => selectedOperatorId && setOperator(selectedOperatorId, true)}
        disabled={saving || !selectedOperatorId}
      >
        {saving ? 'Guardando…' : 'Asignar operador'}
      </button>
    {/if}

    {#if events.length > 0}
      <details>
        <summary>Historial de asignaciones</summary>
        <ul>
          {#each events.slice(0, 10) as event (event.event_id)}
            <li>
              <strong>{eventLabel(event.event_type)}:</strong> {event.target_name}
              <small>{event.actor_name} · {new Date(event.created_at).toLocaleString()}</small>
            </li>
          {/each}
        </ul>
      </details>
    {/if}
  </section>
{/if}

<style>
  .assignment-panel{display:grid;gap:12px;padding:16px;border:1px solid var(--color-border);border-radius:14px;background:var(--color-surface)}
  header{display:flex;justify-content:space-between;align-items:center;gap:12px}
  h3{margin:0;font-size:16px}
  .eyebrow{margin:0 0 4px;color:var(--color-muted);font-size:11px;text-transform:uppercase;letter-spacing:.08em}
  label{display:grid;gap:6px;font-size:13px;color:var(--color-muted)}
  select{width:100%;min-height:40px;padding:8px 10px;border:1px solid var(--color-border);border-radius:8px;background:var(--color-background);color:var(--color-text)}
  button{min-height:36px;padding:7px 12px;border:0;border-radius:8px;cursor:pointer}
  button:disabled{opacity:.55;cursor:not-allowed}
  .primary{background:var(--color-primary);color:white}
  .secondary{background:var(--color-surface-2);color:var(--color-text)}
  .remove{background:transparent;color:var(--color-danger)}
  .operator-list{display:grid;gap:7px}
  .operator-row{display:flex;justify-content:space-between;align-items:center;gap:10px}
  .muted,small{color:var(--color-muted)}
  .error{color:var(--color-danger)}
  details ul{display:grid;gap:7px;padding-left:20px}
  details li small{display:block;font-size:11px}
</style>
