import { AccountRole } from '../types';

export const roleHome: Record<AccountRole, string> = {
  LANDLORD: '/landlord/dashboard',
  TENANT: '/tenant/dashboard',
  TECHNICIAN: '/technician/jobs',
};
