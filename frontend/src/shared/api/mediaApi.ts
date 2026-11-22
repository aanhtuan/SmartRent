import { getAccessToken } from './client';
import { apiClient } from './client';
import { MediaFile } from '../types';

export const mediaApi = {
  download: async (id:string):Promise<Blob> => {
    const token=getAccessToken();
    const base=(import.meta.env.VITE_API_BASE_URL??'').replace(/\/$/,'');
    const response=await fetch(`${base}/api/media/${id}`,{headers:token?{Authorization:`Bearer ${token}`}:{}});
    if(!response.ok)throw new Error('Không có quyền truy cập ảnh hoặc ảnh không còn tồn tại.');
    return response.blob();
  },
  upload: async (
    file: File,
    targetType: 'MAINTENANCE' | 'ROOM' | 'PROPERTY' | 'CONTRACT' | 'INVOICE',
    targetId?: string
  ): Promise<MediaFile> => {
    const formData = new FormData();
    formData.append('file', file);
    formData.append('target_type', targetType);
    if (targetId) {
      formData.append('target_id', targetId);
    }

    return apiClient<MediaFile>('/api/media/upload', {
      method: 'POST',
      body: formData,
    });
  },

  list: async (
    targetType?: string,
    targetId?: string
  ): Promise<MediaFile[]> => {
    return apiClient<MediaFile[]>('/api/media', {
      method: 'GET',
      params: {
        ...(targetType ? { target_type: targetType } : {}),
        ...(targetId ? { target_id: targetId } : {}),
      },
    });
  },

  listByTarget: async (
    targetType: 'MAINTENANCE' | 'ROOM' | 'PROPERTY' | 'CONTRACT' | 'INVOICE',
    targetId: string
  ): Promise<MediaFile[]> => {
    return mediaApi.list(targetType, targetId);
  },

  delete: async (id: string): Promise<void> => {
    return apiClient<void>(`/api/media/${id}`, {
      method: 'DELETE',
    });
  },
};
