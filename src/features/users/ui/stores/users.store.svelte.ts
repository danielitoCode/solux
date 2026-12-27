import { getUsersUseCases } from '$features/users/di';
import { getAuthUser, refreshAuthPermissions } from '$features/auth/ui/stores/auth.store.svelte';
import type { UserPermissionGrant } from '$features/auth/domain/entities';
import type { BackofficeUser } from '../../domain/entities/backoffice-user';
import type { FeatureCatalogItem } from '../../domain/entities/feature-permission';
import type { CreateUserInput, SaveUserPermissionInput } from '../../domain/repository/users-repository';

const useCases = getUsersUseCases();

let users = $state<BackofficeUser[]>([]);
let features = $state<FeatureCatalogItem[]>([]);
let loading = $state(true);
let saving = $state(false);
let updatingUsers = $state<string[]>([]);
let error = $state('');
let success = $state('');

export function getUsersState() {
  return {
    get users() {
      return users;
    },
    get features() {
      return features;
    },
    get loading() {
      return loading;
    },
    get saving() {
      return saving;
    },
    get updatingUsers() {
      return updatingUsers;
    },
    get error() {
      return error;
    },
    get success() {
      return success;
    }
  };
}

export async function loadUsers() {
  loading = true;
  error = '';
  try {
    const [userRows, featureRows] = await Promise.all([
      useCases.list.execute(),
      useCases.listFeatures.execute().catch(() => [] as FeatureCatalogItem[])
    ]);
    users = userRows;
    features = featureRows;
  } catch (e) {
    error = e instanceof Error ? e.message : 'No se pudieron cargar los usuarios.';
  } finally {
    loading = false;
  }
}

export async function loadUserPermissions(userId: string): Promise<UserPermissionGrant[]> {
  return useCases.listUserPermissions.execute(userId);
}

export async function updateUser(
  id: string,
  data: { fullName: string; phone: string | null; role: BackofficeUser['role']; operationalRole: BackofficeUser['operationalRole']; isActive: boolean }
) {
  if (saving) return;
  saving = true;
  error = '';
  success = '';
  try {
    const updated = await useCases.update.execute(id, data);
    users = users.map((user) => (user.id === updated.id ? updated : user));
    if (getAuthUser()?.id === id) {
      await refreshAuthPermissions();
    }
    success = 'Usuario actualizado.';
    return updated;
  } catch (e) {
    error = e instanceof Error ? e.message : 'No se pudo guardar el usuario.';
    throw e;
  } finally {
    saving = false;
  }
}

export async function createUser(input: CreateUserInput) {
  if (saving) return;
  saving = true;
  error = '';
  success = '';
  try {
    const created = await useCases.create.execute(input);
    await loadUsers();
    success = created.warning
      ? `Usuario ${created.email} creado. ${created.warning}`
      : `Usuario ${created.email} creado.`;
    return created;
  } catch (e) {
    error = e instanceof Error ? e.message : 'No se pudo crear el usuario.';
    throw e;
  } finally {
    saving = false;
  }
}

export async function saveUserPermissions(
  userId: string,
  grants: SaveUserPermissionInput[],
  grantedBy: string | null
) {
  if (saving) return;
  saving = true;
  error = '';
  success = '';
  try {
    await useCases.saveUserPermissions.execute(userId, grants, grantedBy);
    if (getAuthUser()?.id === userId) {
      await refreshAuthPermissions();
    }
    success = 'Permisos actualizados.';
  } catch (e) {
    error = e instanceof Error ? e.message : 'No se pudieron guardar los permisos.';
    throw e;
  } finally {
    saving = false;
  }
}

export async function changeUserEmail(userId: string, email: string) {
  if (saving) return;
  saving = true;
  error = '';
  success = '';
  try {
    const message = await useCases.changeEmail.execute(userId, email);
    users = users.map((user) => user.id === userId ? { ...user, email } : user);
    success = message;
  } catch (e) {
    error = e instanceof Error ? e.message : 'No se pudo actualizar el correo.';
    throw e;
  } finally {
    saving = false;
  }
}

export async function toggleUserActive(user: BackofficeUser) {
  if (saving || updatingUsers.includes(user.id)) return;
  error = '';
  success = '';
  updatingUsers = [...updatingUsers, user.id];
  try {
    const updated = await useCases.setActive.execute(user.id, !user.isActive);
    users = users.map((item) => (item.id === updated.id ? updated : item));
    if (getAuthUser()?.id === user.id) {
      await refreshAuthPermissions();
    }
    success = user.isActive ? 'Usuario desactivado.' : 'Usuario activado.';
  } catch (e) {
    error = e instanceof Error ? e.message : 'No se pudo cambiar el estado.';
  } finally {
    updatingUsers = updatingUsers.filter((id) => id !== user.id);
  }
}
