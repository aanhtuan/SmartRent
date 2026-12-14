export type PropertyStatus = 'ACTIVE' | 'INACTIVE';

export interface Property {
  id: string;
  name: string;
  address: string;
  status: PropertyStatus;
  created_at: string;
  updated_at: string;
}

export type PropertyChangeField = 'name' | 'address' | 'status';

export interface PropertyFieldChange {
  old_value: string;
  new_value: string;
}

export interface PropertyChangeHistoryEntry {
  id: string;
  property_id: string;
  changed_by_user_id: string;
  changed_by_email: string;
  changed_at: string;
  changes: Partial<Record<PropertyChangeField, PropertyFieldChange>>;
}

export interface PropertyCreateRequest {
  name: string;
  address: string;
  status?: PropertyStatus;
}

export interface PropertyUpdateRequest {
  name?: string;
  address?: string;
  status?: PropertyStatus;
}
