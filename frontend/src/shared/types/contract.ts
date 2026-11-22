export type ContractStatus = 'ACTIVE' | 'TERMINATED' | 'EXPIRED' | 'DRAFT' | 'PENDING_CONFIRMATION' | 'CONFIRMED' | 'CANCELLED';

export interface Contract {
  id: string;
  tenant_profile_id: string;
  room_id: string;
  start_date: string;
  end_date: string;
  status: ContractStatus;
  legacy_activation?: boolean;
  landlord_handover_at?: string|null;
  tenant_handover_at?: string|null;
  activation_at?: string|null;
  payment_day?: number|null;
  terms?: string|null;
  monthly_rent?: number | null;
  deposit_amount?: number | null;
  tenant_signature?: string | null;
  tenant_signed_at?: string | null;
  landlord_signature?: string | null;
  landlord_signed_at?: string | null;
}

export interface ContractCreateRequest {
  tenant_profile_id: string;
  room_id: string;
  start_date: string;
  end_date: string;
  status?: 'DRAFT';
  payment_day?: number|null;
  terms?: string|null;
  monthly_rent?: number;
  deposit_amount?: number;
}

export interface ContractPatchRequest {
  start_date?: string;
  end_date?: string;
  status?: 'ACTIVE' | 'TERMINATED';
}

export interface ContractFilterParams {
  room_id?: string;
  status?: ContractStatus;
  page?: number;
  page_size?: number;
}
