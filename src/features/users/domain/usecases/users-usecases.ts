import type { UserPermissionGrant } from '$features/auth/domain/entities';
import type { BackofficeUser } from '../entities/backoffice-user';
import type { FeatureCatalogItem } from '../entities/feature-permission';
import type {
  CreateUserInput,
  SaveUserPermissionInput,
  UsersRepository
} from '../repository/users-repository';

export class ListUsers {
  constructor(private readonly repository: UsersRepository) {}
  execute() {
    return this.repository.list();
  }
}

export class UpdateUser {
  constructor(private readonly repository: UsersRepository) {}
  execute(
    id: string,
    data: { fullName: string; phone: string | null; role: BackofficeUser['role']; operationalRole: BackofficeUser['operationalRole']; isActive: boolean }
  ) {
    return this.repository.update(id, data);
  }
}

export class RequestUserEmailChange {
  constructor(private readonly repository: UsersRepository) {}
  execute(id: string, email: string) {
    return this.repository.requestEmailChange(id, email);
  }
}

export class SetUserActive {
  constructor(private readonly repository: UsersRepository) {}
  execute(id: string, active: boolean) {
    return this.repository.setActive(id, active);
  }
}

export class CreateUser {
  constructor(private readonly repository: UsersRepository) {}
  execute(data: CreateUserInput) {
    return this.repository.create(data);
  }
}

export class ListFeatures {
  constructor(private readonly repository: UsersRepository) {}
  execute(): Promise<FeatureCatalogItem[]> {
    return this.repository.listFeatures();
  }
}

export class ListUserPermissions {
  constructor(private readonly repository: UsersRepository) {}
  execute(userId: string): Promise<UserPermissionGrant[]> {
    return this.repository.listUserPermissions(userId);
  }
}

export class SaveUserPermissions {
  constructor(private readonly repository: UsersRepository) {}
  execute(userId: string, grants: SaveUserPermissionInput[], grantedBy: string | null) {
    return this.repository.saveUserPermissions(userId, grants, grantedBy);
  }
}
