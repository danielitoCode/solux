import type { UserRole } from '$features/auth/domain/entities';

export type BackofficeUser = { id: string; email: string; fullName: string; phone: string | null; role: UserRole; operationalRole: 'engineer' | 'operator' | null; isActive: boolean; createdAt: string; updatedAt: string };
