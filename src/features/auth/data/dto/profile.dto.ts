import type { UserRole } from '../../domain/entities';

export interface ProfileDto {
  id: string;
  email: string;
  full_name: string;
  phone: string | null;
  role: UserRole;
  operational_role: 'engineer' | 'operator' | null;
  is_active: boolean;
  created_at: string;
  updated_at: string;
}
