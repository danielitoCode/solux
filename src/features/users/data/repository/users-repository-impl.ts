import type { UserPermissionGrant } from '$features/auth/domain/entities';
import type { BackofficeUser } from '../../domain/entities/backoffice-user';
import type { FeatureCatalogItem } from '../../domain/entities/feature-permission';
import type {
  CreateUserInput,
  SaveUserPermissionInput,
  UsersRepository
} from '../../domain/repository/users-repository';
import { UsersRemoteDataSource } from '../datasources/remote/users-remote-datasource';
import { mapUserDto } from '../mappers/user.mapper';

export class UsersRepositoryImpl implements UsersRepository {
  constructor(private readonly remote = new UsersRemoteDataSource()) {}

  async list() {
    return (await this.remote.list()).map(mapUserDto);
  }

  async update(
    id: string,
    data: { fullName: string; phone: string | null; role: BackofficeUser['role']; operationalRole: BackofficeUser['operationalRole']; isActive: boolean }
  ) {
    return mapUserDto(
      await this.remote.update(id, {
        full_name: data.fullName,
        phone: data.phone,
        role: data.role,
        operational_role: data.role === 'admin' ? null : data.operationalRole,
        is_active: data.isActive
      })
    );
  }

  requestEmailChange(id: string, email: string) {
    return this.remote.requestEmailChange(id, email);
  }

  async setActive(id: string, active: boolean) {
    return mapUserDto(await this.remote.setActive(id, active));
  }

  create(data: CreateUserInput) {
    return this.remote.create(data);
  }

  listFeatures(): Promise<FeatureCatalogItem[]> {
    return this.remote.listFeatures();
  }

  listUserPermissions(userId: string): Promise<UserPermissionGrant[]> {
    return this.remote.listUserPermissions(userId);
  }

  saveUserPermissions(
    userId: string,
    grants: SaveUserPermissionInput[],
    grantedBy: string | null
  ): Promise<UserPermissionGrant[]> {
    return this.remote.saveUserPermissions(userId, grants, grantedBy);
  }
}
