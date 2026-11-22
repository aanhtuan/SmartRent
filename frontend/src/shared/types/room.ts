export type RoomStatus = 'AVAILABLE' | 'OCCUPIED' | 'INACTIVE' | 'MAINTENANCE';

export interface Room {
  id: string;
  property_id: string;
  room_code: string;
  status: RoomStatus;
  occupant_count?: number;
  max_occupants?: number|null;
  monthly_rent?: number | null;
  area_m2?: number | null;
  description?: string | null;
  source_url?: string | null;
  image_urls?: string[];
}

export interface RoomCreateRequest {
  room_code: string;
}

export interface RoomUpdateRequest {
  room_code?: string;
  status?: 'ACTIVE' | 'INACTIVE';
}
