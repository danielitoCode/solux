<script lang="ts">
  import { onMount } from 'svelte';
  import { getAuthUser } from '$features/auth/ui/stores/auth.store.svelte';
  import { supabase } from '$infrastructure/data/supabase-client';
  import type { UserRole } from '$features/auth/domain/entities';
  import type { EditableUserPermission } from '../../domain/entities/feature-permission';
  import type { SaveUserPermissionInput } from '../../domain/repository/users-repository';
  import {
    getUsersState,
    loadUsers,
    loadUserPermissions,
    toggleUserActive,
    updateUser,
    changeUserEmail,
    createUser,
    saveUserPermissions
  } from '../stores/users.store.svelte';

  const viewState = getUsersState();
  const currentUser = $derived(getAuthUser());

  const roleLabels: Record<UserRole, string> = {
    admin: 'Administrador',
    support: 'Soporte',
    sales: 'Ventas'
  };

  let search = $state('');
  let roleFilter = $state('all');
  let statusFilter = $state('all');
  let formMode = $state<'create' | 'edit'>('edit');
  let editingId = $state('');
  let fullName = $state('');
  let email = $state('');
  let password = $state('');
  let phone = $state('');
  let role = $state<UserRole>('support');
  let operationalRole = $state<string>('none');
  type OperationalRole = { code: string; name: string; description: string; isActive: boolean; isSystem: boolean; sortOrder: number; actionKeys: string[] };
  type OperationalAction = { key: string; label: string; description: string };
  let operationalRoles = $state<OperationalRole[]>([]);
  let operationalActions = $state<OperationalAction[]>([]);
  let rolesLoading = $state(false);
  let rolesSaving = $state(false);
  let roleEditorOpen = $state(false);
  let roleEditingCode = $state<string | null>(null);
  let roleName = $state('');
  let roleDescription = $state('');
  let roleActionKeys = $state<string[]>([]);
  let roleNotice = $state('');
  let pendingOperationalGrantUserId = $state<string | null>(null);
  let isActive = $state(true);
  let showForm = $state(false);
  let formNotice = $state('');
  let loadingPerms = $state(false);
  let permRows = $state<EditableUserPermission[]>([]);

  const filteredUsers = $derived(
    viewState.users.filter((user) => {
      const term = search.trim().toLowerCase();
      const matchesSearch =
        !term ||
        [user.fullName, user.email, user.phone ?? ''].some((value) =>
          value.toLowerCase().includes(term)
        );
      return (
        matchesSearch &&
        (roleFilter === 'all' || user.role === roleFilter) &&
        (statusFilter === 'all' || (statusFilter === 'active' ? user.isActive : !user.isActive))
      );
    })
  );

  const activeCount = $derived(viewState.users.filter((user) => user.isActive).length);
  const adminCount = $derived(
    viewState.users.filter((user) => user.role === 'admin' && user.isActive).length
  );

  onMount(() => { void loadUsers(); void loadOperationalRoles(); });

  function toLocalInput(iso: string | null): string {
    if (!iso) return '';
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return '';
    const pad = (n: number) => String(n).padStart(2, '0');
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
  }

  function fromLocalInput(local: string): string | null {
    if (!local.trim()) return null;
    const d = new Date(local);
    if (Number.isNaN(d.getTime())) return null;
    return d.toISOString();
  }

  function emptyPermRows(): EditableUserPermission[] {
    return viewState.features.map((f) => ({
      featureKey: f.key,
      enabled: false,
      canRead: true,
      canWrite: false,
      expiresAtLocal: ''
    }));
  }

  function openCreate() {
    formMode = 'create';
    editingId = '';
    fullName = '';
    email = '';
    password = '';
    phone = '';
    role = 'support';
    operationalRole = 'none';
    isActive = true;
    formNotice = '';
    permRows = emptyPermRows();
    showForm = true;
  }

  async function openEdit(user: (typeof viewState.users)[number]) {
    formMode = 'edit';
    editingId = user.id;
    fullName = user.fullName;
    email = user.email;
    password = '';
    phone = user.phone ?? '';
    role = user.role;
    operationalRole = user.operationalRole && operationalRoles.some((r) => r.code === user.operationalRole && r.isActive) ? user.operationalRole : 'none';
    isActive = user.isActive;
    showForm = true;
    formNotice = '';
    loadingPerms = true;
    permRows = [];
    try {
      const grants = user.role === 'admin' ? [] : await loadUserPermissions(user.id);
      const byKey = new Map(grants.map((g) => [g.featureKey, g]));
      permRows = viewState.features.map((f) => {
        const g = byKey.get(f.key);
        return {
          featureKey: f.key,
          enabled: Boolean(g),
          canRead: g?.canRead ?? true,
          canWrite: g?.canWrite ?? false,
          expiresAtLocal: toLocalInput(g?.expiresAt ?? null)
        };
      });
    } catch {
      permRows = emptyPermRows();
    } finally {
      loadingPerms = false;
    }
  }

  async function loadOperationalRoles() {
    rolesLoading = true;
    try {
      const [rolesResult, actionsResult, matrixResult] = await Promise.all([
        (supabase as any).from('operational_roles').select('code,name,description,is_active,is_system,sort_order').order('sort_order'),
        (supabase as any).from('job_action_catalog').select('action_key,label,description,allowed_roles').order('action_key'),
        (supabase as any).from('operational_role_actions').select('operational_role_code,action_key')
      ]);
      if (rolesResult.error) throw rolesResult.error;
      if (actionsResult.error) throw actionsResult.error;
      if (matrixResult.error) throw matrixResult.error;
      operationalActions = (actionsResult.data ?? []).filter((a: any) => !((a.allowed_roles ?? []).length > 0 && (a.allowed_roles ?? []).every((r: string) => r === 'admin'))).map((a: any) => ({ key:a.action_key, label:a.label, description:a.description ?? '' }));
      const grouped = new Map<string,string[]>();
      for (const row of matrixResult.data ?? []) grouped.set(row.operational_role_code,[...(grouped.get(row.operational_role_code) ?? []),row.action_key]);
      operationalRoles = (rolesResult.data ?? []).map((r: any) => ({ code:r.code,name:r.name,description:r.description ?? '',isActive:r.is_active,isSystem:r.is_system,sortOrder:r.sort_order,actionKeys:grouped.get(r.code) ?? [] }));
    } catch (e) { roleNotice = e instanceof Error ? e.message : 'No se pudieron cargar roles operativos.'; }
    finally { rolesLoading = false; }
  }
  function openNewOperationalRole() { roleEditingCode = null; roleName = ''; roleDescription = ''; roleActionKeys = []; roleNotice = ''; roleEditorOpen = true; }
  function openEditOperationalRole(item: OperationalRole) { if (item.isSystem) return; roleEditingCode = item.code; roleName = item.name; roleDescription = item.description; roleActionKeys = [...item.actionKeys]; roleNotice = ''; roleEditorOpen = true; }
  function toggleRoleAction(key: string, checked: boolean) { roleActionKeys = checked ? [...new Set([...roleActionKeys,key])] : roleActionKeys.filter((x) => x !== key); }
  async function submitOperationalRole(event: SubmitEvent) {
    event.preventDefault(); roleNotice = '';
    const code = roleEditingCode ?? roleName.trim().toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g,'').replace(/[^a-z0-9]+/g,'_').replace(/^_+|_+$/g,'');
    if (!/^[a-z][a-z0-9_]{1,47}$/.test(code)) { roleNotice = 'Código inválido: usa 2-48 caracteres en minúsculas, números o guion bajo.'; return; }
    if (!roleEditingCode && operationalRoles.some((item) => item.code === code)) { roleNotice = 'Ya existe un rol con ese código. Cambia el nombre.'; return; }
    rolesSaving = true;
    try {
      const { error } = await (supabase as any).rpc('admin_save_operational_role',{p_code:code,p_name:roleName.trim(),p_description:roleDescription.trim(),p_action_keys:roleActionKeys,p_sort_order:operationalRoles.length * 10 + 30});
      if (error) throw error;
      roleEditorOpen = false; await loadOperationalRoles();
    } catch (e) { roleNotice = e instanceof Error ? e.message : 'No se pudo guardar el rol.'; }
    finally { rolesSaving = false; }
  }
  async function toggleOperationalRole(item: OperationalRole) {
    if (item.isSystem || !confirm('¿Confirmas el cambio de estado del rol ' + item.name + '?')) return;
    rolesSaving = true;
    try { const { error } = await (supabase as any).rpc('admin_set_operational_role_active',{p_code:item.code,p_is_active:!item.isActive}); if (error) throw error; await loadOperationalRoles(); }
    catch (e) { roleNotice = e instanceof Error ? e.message : 'No se pudo cambiar el estado.'; }
    finally { rolesSaving = false; }
  }
  async function grantOperationalRoleActions(userId: string, code: string) {
    const { data: matrix, error: matrixError } = await (supabase as any).from('operational_role_actions').select('action_key').eq('operational_role_code',code);
    if (matrixError) throw matrixError;
    const { data: current, error: currentError } = await (supabase as any).from('job_action_permissions').select('action_key,expires_at').eq('user_id',userId).is('revoked_at',null);
    if (currentError) throw currentError;
    const now = Date.now();
    const grants = new Set((current ?? []).filter((r: any) => !r.expires_at || new Date(r.expires_at).getTime() > now).map((r: any) => r.action_key));
    for (const row of matrix ?? []) if (!grants.has(row.action_key)) {
      const result = await (supabase as any).rpc('admin_grant_job_action',{p_user_id:userId,p_action_key:row.action_key,p_expires_at:null,p_reason:'Asignación de rol operativo: ' + code});
      if (result.error) throw result.error;
    }
  }

  function closeForm() {
    if (!viewState.saving) showForm = false;
  }

  function toggleEnabled(index: number, enabled: boolean) {
    const row = permRows[index];
    if (!row) return;
    permRows[index] = {
      ...row,
      enabled,
      canRead: enabled ? row.canRead || true : row.canRead,
      canWrite: enabled ? row.canWrite : false
    };
  }

  function setCanWrite(index: number, canWrite: boolean) {
    const row = permRows[index];
    if (!row) return;
    permRows[index] = {
      ...row,
      canWrite,
      canRead: canWrite ? true : row.canRead,
      enabled: canWrite ? true : row.enabled
    };
  }

  function setCanRead(index: number, canRead: boolean) {
    const row = permRows[index];
    if (!row) return;
    permRows[index] = {
      ...row,
      canRead,
      canWrite: canRead ? row.canWrite : false,
      enabled: canRead || row.canWrite ? true : row.enabled
    };
  }

  function buildGrants(): SaveUserPermissionInput[] {
    return permRows
      .filter((r) => r.enabled && (r.canRead || r.canWrite))
      .map((r) => ({
        featureKey: r.featureKey,
        canRead: r.canRead || r.canWrite,
        canWrite: r.canWrite,
        expiresAt: fromLocalInput(r.expiresAtLocal)
      }));
  }

  async function save(event: SubmitEvent) {
    event.preventDefault();
    if (viewState.saving) return;
    formNotice = '';

    if (formMode === 'create') {
      if (password.trim().length < 8) {
        formNotice = 'La contraseña debe tener al menos 8 caracteres.';
        return;
      }
      try {
        await createUser({
          email: email.trim().toLowerCase(),
          password: password.trim(),
          fullName: fullName.trim(),
          phone: phone.trim() || null,
          role,
          operationalRole: role === 'admin' || operationalRole === 'none' ? null : operationalRole,
          isActive,
          permissions: role === 'admin' ? [] : buildGrants()
        });
        if (!viewState.error) showForm = false;
      } catch {
        /* store */
      }
      return;
    }

    const user = viewState.users.find((item) => item.id === editingId);
    if (!user) return;

    if (user.id === currentUser?.id && (!isActive || role !== 'admin')) {
      formNotice =
        'No puedes desactivar tu propia cuenta ni quitarte el rol de administrador.';
      return;
    }

    const nextEmail = email.trim().toLowerCase();
    const emailChanged = nextEmail !== user.email.toLowerCase();
    if (emailChanged && !confirm('El cambio se aplicará inmediatamente y marcará el correo como confirmado en Supabase Auth. Continúa únicamente si verificaste por otro canal que el usuario controla esta dirección. ¿Confirmas?')) return;

    try {
      const previousOperationalRole = user.operationalRole;
      const nextOperationalRole = role === 'admin' || operationalRole === 'none' ? null : operationalRole;
      if (emailChanged) await changeUserEmail(user.id, nextEmail);
      await updateUser(user.id, {
        fullName: fullName.trim(),
        phone: phone.trim() || null,
        role,
        operationalRole: nextOperationalRole,
        isActive
      });
      if (!nextOperationalRole) {
        pendingOperationalGrantUserId = null;
      } else if (
        previousOperationalRole !== nextOperationalRole ||
        pendingOperationalGrantUserId === user.id
      ) {
        pendingOperationalGrantUserId = user.id;
        await grantOperationalRoleActions(user.id, nextOperationalRole);
        pendingOperationalGrantUserId = null;
      }

      if (role !== 'admin') {
        await saveUserPermissions(user.id, buildGrants(), currentUser?.id ?? null);
      } else {
        await saveUserPermissions(user.id, [], currentUser?.id ?? null);
      }

      if (nextEmail !== user.email.toLowerCase()) {
        await changeUserEmail(user.id, nextEmail);
      }
      if (!viewState.error) showForm = false;
    } catch (e) {
      formNotice = e instanceof Error ? e.message : 'No se pudieron guardar los cambios del usuario.';
    }
  }

  async function toggle(user: (typeof viewState.users)[number]) {
    if (user.id === currentUser?.id) return;
    if (!confirm(`¿Confirmas ${user.isActive ? 'desactivar' : 'activar'} a ${user.fullName}?`))
      return;
    await toggleUserActive(user);
  }

  function date(value: string) {
    return new Intl.DateTimeFormat('es', {
      day: '2-digit',
      month: 'short',
      year: 'numeric'
    }).format(new Date(value));
  }

  function featureLabel(key: string) {
    return viewState.features.find((f) => f.key === key)?.label ?? key;
  }

  function featureDescription(key: string) {
    return viewState.features.find((f) => f.key === key)?.description ?? '';
  }
</script>

<svelte:head><title>Usuarios | SOLUX Backoffice</title></svelte:head>

<section class="page">
  <div class="section-head">
    <div>
      <div class="eyebrow">Administración</div>
      <h2>Gestión de usuarios</h2>
    </div>
    <p>Administra cuentas internas, roles y permisos por módulo.</p>
  </div>

  <div class="stats">
    <article>
      <span>Usuarios registrados</span>
      <strong>{viewState.users.length}</strong>
    </article>
    <article>
      <span>Cuentas activas</span>
      <strong>{activeCount}</strong>
    </article>
    <article>
      <span>Administradores</span>
      <strong>{adminCount}</strong>
    </article>
  </div>

  <section class="card roles-card">
    <div class="roles-head"><div><h3>Roles operativos</h3><p>Catálogo y matriz cargados desde Supabase.</p></div><button type="button" onclick={openNewOperationalRole} disabled={rolesLoading || rolesSaving}>Nuevo rol</button></div>
    {#if roleNotice && !roleEditorOpen}<p class="notice error" role="alert">{roleNotice}</p>{/if}
    {#if rolesLoading}<p class="empty-inline">Cargando roles…</p>{:else}<div class="roles-list">{#each operationalRoles as item (item.code)}<article class="role-item"><div><strong>{item.name}</strong><small>{item.code} · {item.actionKeys.length} acciones · {item.isSystem ? 'Sistema' : 'Personalizado'}</small>{#if item.description}<p>{item.description}</p>{/if}</div><span class:inactive={!item.isActive} class="role-state">{item.isActive ? 'Activo' : 'Inactivo'}</span><div class="actions"><button type="button" onclick={() => openEditOperationalRole(item)} disabled={item.isSystem || rolesSaving}>Editar</button><button type="button" onclick={() => toggleOperationalRole(item)} disabled={item.isSystem || rolesSaving}>{item.isActive ? 'Desactivar' : 'Activar'}</button></div></article>{/each}</div>{/if}
    {#if roleEditorOpen}<form class="role-editor" onsubmit={submitOperationalRole}><h4>{roleEditingCode ? 'Editar rol personalizado' : 'Crear rol personalizado'}</h4><div class="form-grid"><div><label>Nombre</label><input bind:value={roleName} required maxlength="80" /></div><div><label>Código</label><input value={roleEditingCode ?? 'Se genera desde el nombre'} disabled /></div><div class="role-description"><label>Descripción</label><input bind:value={roleDescription} maxlength="240" /></div></div><p class="hint">Acciones administrativas reservadas excluidas. Matriz de roles de sistema inmutable.</p><div class="action-grid">{#each operationalActions as action (action.key)}<label class="action-option"><input type="checkbox" checked={roleActionKeys.includes(action.key)} onchange={(event) => toggleRoleAction(action.key,event.currentTarget.checked)} /><span><strong>{action.label}</strong><small>{action.key} · {action.description}</small></span></label>{/each}</div><div class="editor-actions"><button type="button" onclick={() => (roleEditorOpen = false)}>Cancelar</button><button type="submit" disabled={rolesSaving || !roleName.trim()}>{rolesSaving ? 'Guardando…' : 'Guardar rol'}</button></div></form>{/if}
  </section>

  <div class="toolbar">
    <div class="search">
      <label>Buscar</label>
      <input bind:value={search} placeholder="Nombre, correo o teléfono" />
    </div>
    <div>
      <label>Rol</label>
      <select bind:value={roleFilter}>
        <option value="all">Todos los roles</option>
        <option value="admin">Administrador</option>
        <option value="support">Soporte</option>
        <option value="sales">Ventas</option>
      </select>
    </div>
    <div>
      <label>Estado</label>
      <select bind:value={statusFilter}>
        <option value="all">Todos</option>
        <option value="active">Activos</option>
        <option value="inactive">Inactivos</option>
      </select>
    </div>
    <button type="button" onclick={openCreate} disabled={viewState.saving}>Nuevo usuario</button>
  </div>

  {#if viewState.error}<p class="notice error" role="alert">{viewState.error}</p>{/if}
  {#if formNotice}<p class="notice error" role="alert">{formNotice}</p>{/if}
  {#if viewState.success}<p class="notice success" role="status">{viewState.success}</p>{/if}

  {#if showForm}
    <form class="card editor" onsubmit={save}>
      <div class="editor-head">
        <div>
          <h3>{formMode === 'create' ? 'Nuevo usuario' : 'Editar usuario'}</h3>
          <p>
            {formMode === 'create'
              ? 'Crea cuenta Auth + perfil y permisos iniciales.'
              : 'Perfil, rol y permisos por módulo.'}
          </p>
        </div>
        <button type="button" onclick={closeForm} disabled={viewState.saving}>Cancelar</button>
      </div>

      <div class="form-grid">
        <div>
          <label>Nombre completo</label>
          <input bind:value={fullName} required maxlength="120" />
        </div>
        <div>
          <label>Correo</label>
          {#if formMode === 'create'}
            <input type="email" bind:value={email} required autocomplete="off" />
          {:else}
            <input type="email" bind:value={email} required autocomplete="off" />
          {/if}
        </div>
        {#if formMode === 'create'}
          <div>
            <label>Contraseña temporal</label>
            <input
              type="password"
              bind:value={password}
              required
              minlength="8"
              autocomplete="new-password"
              placeholder="Mínimo 8 caracteres"
            />
          </div>
        {/if}
        <div>
          <label>Teléfono</label>
          <input bind:value={phone} maxlength="40" />
        </div>
        <div>
          <label>Rol</label>
          <select bind:value={role}>
            <option value="admin">Administrador</option>
            <option value="support">Soporte</option>
            <option value="sales">Ventas</option>
          </select>
        </div>
        <div>
          <label>Rol operativo</label>
          <select bind:value={operationalRole} disabled={role === 'admin'}>
            <option value="none">Sin acceso operativo</option>
            {#each operationalRoles.filter((item) => item.isActive) as item (item.code)}<option value={item.code}>{item.name}</option>{/each}
          </select>
          <small>Backend valida matriz, grants individuales y contexto de trabajo.</small>
        </div>
        <label class="active-toggle">
          <input type="checkbox" bind:checked={isActive} />
          Cuenta activa
        </label>
      </div>

      <div class="perms">
        <div class="perms-head">
          <h4>Permisos por módulo</h4>
          {#if role === 'admin'}
            <p class="hint">Los administradores tienen acceso total. No necesitan grants individuales.</p>
          {:else}
            <p class="hint">
              Activa módulos y, si quieres, una fecha de caducidad. Sin fecha = indefinido.
            </p>
          {/if}
        </div>

        {#if role === 'admin'}
          <p class="empty-inline">Acceso completo por rol administrador.</p>
        {:else if loadingPerms}
          <p class="empty-inline">Cargando permisos…</p>
        {:else if !permRows.length}
          <p class="empty-inline">
            No hay catálogo de módulos. Verifica que la migración 025 esté aplicada.
          </p>
        {:else}
          <div class="perm-table">
            <div class="perm-row head">
              <span>Módulo</span>
              <span>Activo</span>
              <span>Lectura</span>
              <span>Escritura</span>
              <span>Caduca</span>
            </div>
            {#each permRows as row, i (row.featureKey)}
              <div class="perm-row" class:on={row.enabled}>
                <div class="mod">
                  <strong>{featureLabel(row.featureKey)}</strong>
                  <small>{featureDescription(row.featureKey)}</small>
                </div>
                <label class="check">
                  <input
                    type="checkbox"
                    checked={row.enabled}
                    onchange={(e) => toggleEnabled(i, e.currentTarget.checked)}
                  />
                </label>
                <label class="check">
                  <input
                    type="checkbox"
                    checked={row.canRead}
                    disabled={!row.enabled}
                    onchange={(e) => setCanRead(i, e.currentTarget.checked)}
                  />
                </label>
                <label class="check">
                  <input
                    type="checkbox"
                    checked={row.canWrite}
                    disabled={!row.enabled}
                    onchange={(e) => setCanWrite(i, e.currentTarget.checked)}
                  />
                </label>
                <input
                  type="datetime-local"
                  value={row.expiresAtLocal}
                  disabled={!row.enabled}
                  oninput={(e) => {
                    permRows[i] = { ...row, expiresAtLocal: e.currentTarget.value };
                  }}
                />
              </div>
            {/each}
          </div>
        {/if}
      </div>

      <div class="editor-actions">
        <button type="submit" disabled={viewState.saving || loadingPerms}>
          {#if viewState.saving}
            {formMode === 'create' ? 'Creando…' : 'Guardando…'}
          {:else}
            {formMode === 'create' ? 'Crear usuario' : 'Guardar cambios'}
          {/if}
        </button>
      </div>
    </form>
  {/if}

  <div class="card table-card">
    {#if viewState.loading}
      <p class="empty">Cargando usuarios…</p>
    {:else if filteredUsers.length === 0}
      <p class="empty">No hay usuarios que coincidan con los filtros.</p>
    {:else}
      <div class="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Usuario</th>
              <th>Rol</th>
              <th>Estado</th>
              <th>Alta</th>
              <th>Acciones</th>
            </tr>
          </thead>
          <tbody>
            {#each filteredUsers as user (user.id)}
              <tr>
                <td>
                  <div class="identity">
                    <span class="avatar">{user.fullName.trim().charAt(0).toUpperCase() || '?'}</span>
                    <div>
                      <strong>{user.fullName}</strong>
                      <small>{user.email}</small>
                      {#if user.phone}<small>{user.phone}</small>{/if}
                    </div>
                  </div>
                </td>
                <td>
                  <span class="role">{roleLabels[user.role]}</span>
                  {#if user.operationalRole}
                    <small class="operational-role">
                      {operationalRoles.find((item) => item.code === user.operationalRole)?.name ?? user.operationalRole}
                    </small>
                  {/if}
                </td>
                <td><span class="status">{user.isActive ? 'Activo' : 'Inactivo'}</span></td>
                <td>{date(user.createdAt)}</td>
                <td>
                  <div class="actions">
                    <button
                      type="button"
                      onclick={() => openEdit(user)}
                      disabled={viewState.saving || viewState.updatingUsers.includes(user.id)}
                      >Editar</button
                    >
                    <button
                      type="button"
                      disabled={user.id === currentUser?.id ||
                        viewState.saving ||
                        viewState.updatingUsers.includes(user.id)}
                      onclick={() => toggle(user)}
                      >{user.isActive ? 'Desactivar' : 'Activar'}</button
                    >
                  </div>
                </td>
              </tr>
            {/each}
          </tbody>
        </table>
      </div>
    {/if}
    <div class="table-footer">
      Mostrando {filteredUsers.length} de {viewState.users.length} usuarios
    </div>
  </div>
</section>

<style>
  .page {
    padding: clamp(20px, 3vw, 36px);
    max-width: 1400px;
    margin: 0 auto;
  }
  .section-head {
    display: flex;
    align-items: end;
    justify-content: space-between;
    gap: 24px;
    margin-bottom: 24px;
  }
  .section-head h2 {
    margin: 4px 0;
  }
  .section-head p {
    color: var(--color-muted);
    max-width: 380px;
  }
  .eyebrow {
    font-size: 11px;
    font-weight: 800;
    letter-spacing: 0.1em;
    text-transform: uppercase;
    color: var(--color-primary);
  }
  .stats {
    display: grid;
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 14px;
    margin-bottom: 20px;
  }
  .stats article,
  .card {
    background: var(--color-surface);
    border: 1px solid var(--color-border);
    border-radius: 16px;
  }
  .stats article {
    padding: 18px;
    display: grid;
    gap: 8px;
  }
  .stats span {
    font-size: 13px;
    color: var(--color-muted);
  }
  .stats strong {
    font-size: 28px;
  }
  .roles-card { padding:18px; margin-bottom:16px; }
  .roles-head { display:flex; justify-content:space-between; align-items:center; gap:16px; margin-bottom:14px; }
  .roles-head h3 { margin:0 0 4px; }
  .roles-head p { margin:0; color:var(--color-muted); font-size:12px; }
  .roles-list { display:grid; gap:8px; }
  .role-item { display:grid; grid-template-columns:minmax(0,1fr) auto auto; align-items:center; gap:14px; padding:12px; border:1px solid var(--color-border); border-radius:12px; }
  .role-item > div:first-child { display:grid; gap:3px; }
  .role-item small,.role-item p { color:var(--color-muted); font-size:11px; }
  .role-item p { margin:2px 0 0; }
  .role-state { font-size:11px; font-weight:700; padding:5px 9px; border-radius:999px; background:var(--color-surface-2); }
  .role-state.inactive { color:#b91c1c; }
  .role-editor { margin-top:16px; padding-top:16px; border-top:1px solid var(--color-border); }
  .role-editor h4 { margin:0 0 14px; }
  .role-description { grid-column:1/-1; }
  .action-grid { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:8px; margin-top:14px; }
  .action-option { display:flex; align-items:flex-start; gap:9px; padding:10px; border:1px solid var(--color-border); border-radius:10px; }
  .action-option input { width:auto; min-height:0; margin-top:3px; }
  .action-option span { display:grid; gap:3px; min-width:0; }
  .action-option strong { font-size:12px; }
  .action-option small { font-size:10px; color:var(--color-muted); overflow-wrap:anywhere; }
  .toolbar {
    display: flex;
    align-items: end;
    gap: 12px;
    padding: 16px;
    background: var(--color-surface);
    border: 1px solid var(--color-border);
    border-radius: 16px;
    margin-bottom: 16px;
  }
  .toolbar > div {
    display: grid;
    gap: 6px;
    min-width: 150px;
  }
  .toolbar .search {
    flex: 1;
  }
  .toolbar input,
  .toolbar select,
  input,
  select {
    width: 100%;
    box-sizing: border-box;
    min-height: 42px;
    padding: 9px 11px;
    border: 1px solid var(--color-border);
    border-radius: 10px;
    background: var(--color-background);
    color: var(--color-text);
    font: inherit;
  }
  button {
    border: 1px solid var(--color-border);
    border-radius: 9px;
    background: transparent;
    color: var(--color-text);
    padding: 9px 11px;
    font-weight: 600;
    cursor: pointer;
  }
  button:disabled {
    opacity: 0.45;
    cursor: not-allowed;
  }
  .table-card {
    overflow: hidden;
  }
  .table-wrap {
    overflow-x: auto;
  }
  table {
    border-collapse: collapse;
    width: 100%;
    text-align: left;
    font-size: 13px;
  }
  th {
    padding: 13px 16px;
    background: var(--color-surface-2);
    font-size: 11px;
    color: var(--color-muted);
  }
  td {
    padding: 14px 16px;
    border-top: 1px solid var(--color-border);
  }
  .identity {
    display: flex;
    align-items: center;
    gap: 11px;
  }
  .identity > div {
    display: grid;
    gap: 3px;
  }
  .identity small {
    font-size: 12px;
    color: var(--color-muted);
  }
  .avatar {
    width: 38px;
    height: 38px;
    display: grid;
    place-items: center;
    border-radius: 12px;
    background: var(--color-surface-2);
    color: var(--color-primary);
    font-weight: 800;
  }
  .role,
  .status {
    display: inline-flex;
    border-radius: 999px;
    padding: 5px 9px;
    font-size: 11px;
    font-weight: 700;
    background: var(--color-surface-2);
  }
  .operational-role { display: block; margin-top: 5px; color: var(--color-muted); font-size: 11px; }
  .actions {
    display: flex;
    gap: 6px;
  }
  .table-footer {
    padding: 12px 16px;
    border-top: 1px solid var(--color-border);
    font-size: 12px;
    color: var(--color-muted);
  }
  .empty {
    padding: 30px;
    text-align: center;
    color: var(--color-muted);
  }
  .empty-inline {
    margin: 0;
    padding: 12px 0;
    color: var(--color-muted);
    font-size: 13px;
  }
  .notice {
    padding: 12px 14px;
    border-radius: 10px;
    font-size: 13px;
    margin: 12px 0;
  }
  .notice.error {
    color: #b91c1c;
    background: #fee2e2;
  }
  .notice.success {
    color: #15803d;
    background: #dcfce7;
  }
  .editor {
    padding: 20px;
    margin-bottom: 16px;
  }
  .editor-head {
    display: flex;
    justify-content: space-between;
    gap: 16px;
    margin-bottom: 18px;
  }
  .form-grid {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 14px;
  }
  .form-grid > div {
    display: grid;
    gap: 6px;
  }
  .active-toggle {
    display: flex;
    align-items: center;
    gap: 8px;
  }
  .perms {
    margin-top: 22px;
    padding-top: 18px;
    border-top: 1px solid var(--color-border);
  }
  .perms-head h4 {
    margin: 0 0 4px;
    font-size: 15px;
  }
  .hint {
    margin: 0 0 14px;
    font-size: 12px;
    color: var(--color-muted);
  }
  .perm-table {
    display: grid;
    gap: 6px;
  }
  .perm-row {
    display: grid;
    grid-template-columns: minmax(160px, 1.4fr) 70px 70px 80px minmax(160px, 1fr);
    gap: 10px;
    align-items: center;
    padding: 10px 12px;
    border: 1px solid var(--color-border);
    border-radius: 12px;
    background: var(--color-background);
  }
  .perm-row.head {
    background: transparent;
    border: 0;
    padding: 0 12px 4px;
    font-size: 11px;
    font-weight: 700;
    color: var(--color-muted);
    text-transform: uppercase;
    letter-spacing: 0.04em;
  }
  .perm-row.on {
    border-color: color-mix(in srgb, var(--color-primary) 35%, var(--color-border));
    background: color-mix(in srgb, var(--color-primary) 6%, var(--color-background));
  }
  .mod {
    display: grid;
    gap: 2px;
    min-width: 0;
  }
  .mod strong {
    font-size: 13px;
  }
  .mod small {
    font-size: 11px;
    color: var(--color-muted);
  }
  .check {
    display: flex;
    justify-content: center;
  }
  .editor-actions {
    display: flex;
    justify-content: flex-end;
    margin-top: 18px;
  }
  @media (max-width: 900px) {
    .perm-row,
    .perm-row.head {
      grid-template-columns: 1fr 1fr;
    }
    .perm-row.head {
      display: none;
    }
  }
  @media (max-width: 850px) {
    .section-head {
      display: block;
    }
    .toolbar {
      flex-wrap: wrap;
    }
    .toolbar .search {
      flex-basis: 100%;
    }
  }
  @media (max-width: 650px) { .role-item { grid-template-columns:1fr auto; } .role-item .actions { grid-column:1/-1; } }
  @media (max-width: 520px) {
    .stats,
    .form-grid,
    .action-grid {
      grid-template-columns: 1fr;
    }
  }
</style>
