import { apiClient } from './client';
import { PageResponse } from '../types';
import { RepairCommand } from './technicianApi';

export type RepairPaymentStatus = 'AWAITING_REVIEW' | 'AWAITING_TENANT' | 'READY_TO_PAY' | 'PAID' | 'NO_CHARGE' | 'REJECTED' | 'SUPERSEDED';
export interface RepairPayment {
  report_id: string; request_id: string; amount: number; payment_qr_media_id: string | null;
  work_description: string; created_at: string; status: RepairPaymentStatus; revision: number;
  tenant_feedback: { status: 'COMPLETED' | 'PROCESSING'; note: string | null; created_at: string } | null;
  receipt: { amount: number; transfer_reference: string; note: string | null; paid_at: string } | null;
}
export const repairPaymentApi = {
  list: (id: string, page = 1) => apiClient<PageResponse<RepairPayment>>(`/api/maintenance-requests/${id}/repair-payments`, { params: { page, page_size: 20 } }),
  technician: (page = 1) => apiClient<PageResponse<RepairPayment>>('/api/technician-repair-payments', { params: { page, page_size: 20 } }),
  confirm: (id: string, report: string, body: RepairCommand & { transfer_reference: string; note: string; confirmed: boolean }) =>
    apiClient<RepairPayment>(`/api/maintenance-requests/${id}/repair-payments/${report}/confirm`, { method: 'POST', body: JSON.stringify(body) }),
};
