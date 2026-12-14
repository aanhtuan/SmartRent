import { apiClient } from './client';
import {
  PageResponse,
  PaginationParams,
  Property,
  PropertyChangeHistoryEntry,
  PropertyCreateRequest,
  PropertyUpdateRequest,
} from '../types';

export const propertyApi = {
  list: async (params?: PaginationParams): Promise<PageResponse<Property>> => {
    return apiClient<PageResponse<Property>>('/api/properties', {
      method: 'GET',
      params: {
        page: params?.page ?? 1,
        page_size: params?.page_size ?? 20,
      },
    });
  },

  get: async (id: string): Promise<Property> => {
    return apiClient<Property>(`/api/properties/${id}`, {
      method: 'GET',
    });
  },

  listHistory: async (
    id: string,
    params?: PaginationParams
  ): Promise<PageResponse<PropertyChangeHistoryEntry>> => {
    return apiClient<PageResponse<PropertyChangeHistoryEntry>>(
      `/api/properties/${id}/history`,
      {
        method: 'GET',
        params: {
          page: params?.page ?? 1,
          page_size: params?.page_size ?? 20,
        },
      }
    );
  },

  create: async (data: PropertyCreateRequest): Promise<Property> => {
    return apiClient<Property>('/api/properties', {
      method: 'POST',
      body: JSON.stringify(data),
    });
  },

  update: async (id: string, data: PropertyUpdateRequest): Promise<Property> => {
    return apiClient<Property>(`/api/properties/${id}`, {
      method: 'PATCH',
      body: JSON.stringify(data),
    });
  },
};
