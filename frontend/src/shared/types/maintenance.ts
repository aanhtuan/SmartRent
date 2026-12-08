export type MaintenanceCategory =
  | 'ELECTRICITY'
  | 'PLUMBING'
  | 'INTERNET'
  | 'AIR_CONDITIONER'
  | 'FURNITURE'
  | 'CLEANING'
  | 'NOISE'
  | 'SECURITY'
  | 'OTHER';

export type MaintenancePriority = 'LOW' | 'MEDIUM' | 'HIGH';

export type AiClassificationStatus =
  | 'NOT_REQUESTED'
  | 'CLASSIFIED'
  | 'NEEDS_INFORMATION'
  | 'INVALID'
  | 'UNAVAILABLE';

export type MaintenanceStatus = 'PENDING' | 'PROCESSING' | 'AWAITING_CONFIRMATION' | 'COMPLETED' | 'CANCELLED';

export interface Classification {
  category: MaintenanceCategory;
  priority: MaintenancePriority;
  summary: string;
  missing_information: string[];
  confidence: number;
}

export interface MaintenancePreviewRequest {
  room_id: string;
  original_description: string;
}

export interface MaintenancePreviewResponse {
  room_id: string;
  original_description: string;
  ai_classification_status: AiClassificationStatus;
  classification: Classification | null;
  preview_token: string;
  expires_at: string;
}

export interface MaintenanceCreateRequest {
  category?: MaintenanceCategory;
  priority?: MaintenancePriority;
  room_id: string;
  original_description: string;
  submission_key: string;
  preview_token?: string | null;
}

export interface MaintenanceStatusUpdateRequest {
  submission_key?: string;
  status: 'PROCESSING' | 'AWAITING_CONFIRMATION' | 'COMPLETED' | 'CANCELLED';
  completion_note?: string;
  revision?: number;
  cancellation_reason?: string | null;
}

export interface MaintenanceClassifyRequest {
  additional_information?: string;
}

export interface Maintenance {
  workflow_revision?: number;
  completion_note?: string|null;
  id: string;
  room_id: string;
  original_description: string;
  category: MaintenanceCategory | null;
  priority: MaintenancePriority | null;
  ai_summary: string | null;
  ai_confidence: number | null;
  ai_missing_information: string[];
  ai_classification_status: AiClassificationStatus;
  status: MaintenanceStatus;
  cancellation_reason: string | null;
  created_at: string;
  updated_at: string;
}

export interface MaintenanceWorkLog {
  id: string;
  performed_by: string;
  work_description: string;
  created_at: string;
}

export interface MaintenanceWorkLogCreateRequest {
  performed_by: string;
  work_description: string;
}

export interface MaintenanceFilterParams {
  room_id?: string;
  status?: string;
  priority?: string;
  page?: number;
  page_size?: number;
}
