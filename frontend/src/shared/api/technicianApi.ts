import { apiClient } from './client';
import { PageResponse } from '../types';

export interface Technician {
  id: string; user_id: string; landlord_id: string; full_name: string;
  phone_number: string | null; is_active: boolean; revision: number; created_at: string;
}
export interface RepairAssignment {
  id: string; request_id: string; technician_id: string; instructions: string;
  assigned_by: string; created_at: string; ended_at: string | null;
}
export interface WorkReport {
  id: string; assignment_id: string; author_id: string; kind: 'PROGRESS' | 'RESULT';
  description: string; created_at: string; decision: 'APPROVED' | 'REJECTED' | null;
  review_reason: string | null; reviewed_at: string | null; media_ids: string[];
  repair_amount?: number | null; payment_qr_media_id?: string | null;
}
export interface TechnicianJob {
  id: string; room_code: string; property_name: string; address: string;
  original_description: string; priority: string | null; status: 'PROCESSING' | 'AWAITING_CONFIRMATION';
  workflow_revision: number; assignment: RepairAssignment;
}
export interface RepairCommand { revision: number; submission_key: string }
export const technicianApi = {
  list: (page = 1) => apiClient<PageResponse<Technician>>('/api/technicians', { params: { page, page_size: 20 } }),
  provision: (body: { email: string; password: string; full_name: string; phone_number?: string }) =>
    apiClient<Technician>('/api/technicians/provision', { method: 'POST', body: JSON.stringify(body) }),
  disable: (id: string, revision: number) => apiClient<Technician>(`/api/technicians/${id}/disable`, { method: 'POST', body: JSON.stringify({ revision }) }),
  jobs: (page = 1) => apiClient<PageResponse<TechnicianJob>>('/api/technician-jobs', { params: { page, page_size: 20 } }),
  job: (id: string) => apiClient<TechnicianJob>(`/api/technician-jobs/${id}`),
  assignment: (id: string) => apiClient<RepairAssignment | null>(`/api/maintenance-requests/${id}/assignment`),
  assign: (id: string, body: RepairCommand & { technician_id: string; instructions: string }) =>
    apiClient<RepairAssignment>(`/api/maintenance-requests/${id}/assignment`, { method: 'POST', body: JSON.stringify(body) }),
  revoke: (id: string, body: RepairCommand) => apiClient<void>(`/api/maintenance-requests/${id}/assignment/revoke`, { method: 'POST', body: JSON.stringify(body) }),
  reports: (id: string, technician: boolean, page = 1) => apiClient<PageResponse<WorkReport>>(
    `/api/${technician ? 'technician-jobs' : 'maintenance-requests'}/${id}/work-reports`, { params: { page, page_size: 20 } }),
  report: (id: string, body: RepairCommand & { kind: WorkReport['kind']; description: string; media_ids: string[]; repair_amount?: number; payment_qr_media_id?: string | null }) =>
    apiClient<WorkReport>(`/api/technician-jobs/${id}/work-reports`, { method: 'POST', body: JSON.stringify(body) }),
  review: (id: string, report: string, body: RepairCommand & { decision: 'APPROVED' | 'REJECTED'; reason: string }) =>
    apiClient<WorkReport>(`/api/maintenance-requests/${id}/work-reports/${report}/review`, { method: 'POST', body: JSON.stringify(body) }),
};
