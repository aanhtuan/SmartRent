import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import {MemoryRouter} from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { TenantMaintenance } from '@/features/maintenance/TenantMaintenance';
import { maintenanceApi, contractApi } from '@/shared/api';

describe('Tenant Maintenance Internal Workflow', () => {
  let queryClient: QueryClient;

  beforeEach(() => {
    queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    });
    vi.restoreAllMocks();

    // Mock active contracts query
    vi.spyOn(contractApi, 'list').mockResolvedValue({
      items: [
        {
          id: 'contract-1',
          tenant_profile_id: 'tenant-1',
          room_id: 'room-101',
          start_date: '2026-01-01',
          end_date: '2026-12-31',
          status: 'ACTIVE',
        },
      ],
      page: 1,
      page_size: 10,
    });

    // Mock maintenance list
    vi.spyOn(maintenanceApi, 'list').mockResolvedValue({
      items: [],
      page: 1,
      page_size: 10,
    });
  });

  const renderComponent = () =>
    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter><TenantMaintenance /></MemoryRouter>
      </QueryClientProvider>
    );

  it('opens a manual form without an AI action or a preview call', async () => {
    const preview = vi.spyOn(maintenanceApi, 'preview');
    renderComponent();
    fireEvent.click(screen.getByRole('button', { name: /Báo sự cố mới/i }));
    await screen.findByLabelText(/Mô tả sự cố chi tiết/i);
    expect(screen.queryByRole('button', { name: /Phân tích với AI/i })).not.toBeInTheDocument();
    expect(preview).not.toHaveBeenCalled();
  });

  it('submits the original description manually without AI', async () => {
    const submitSpy = vi.spyOn(maintenanceApi, 'submit').mockResolvedValue({
      id: 'maint-2',
      room_id: 'room-101',
      original_description: 'Bóng đèn trần bị cháy',
      category: null,
      priority: null,
      ai_summary: null,
      ai_confidence: null,
      ai_missing_information: [],
      ai_classification_status: 'NOT_REQUESTED',
      status: 'PENDING',
      cancellation_reason: null,
      created_at: '2026-10-25T14:30:00Z',
      updated_at: '2026-10-25T14:30:00Z',
    });

    renderComponent();

    fireEvent.click(screen.getByRole('button', { name: /Báo sự cố mới/i }));

    await waitFor(() => {
      expect(screen.getByLabelText(/Mô tả sự cố chi tiết/i)).toBeInTheDocument();
    });

    const roomSelect = screen.getByLabelText(/Chọn phòng gặp sự cố/i);
    fireEvent.change(roomSelect, { target: { value: 'room-101' } });

    fireEvent.change(screen.getByLabelText(/Mô tả sự cố chi tiết/i), {
      target: { value: 'Bóng đèn trần bị cháy' },
    });

    // Click safe manual fallback button
    const fallbackBtn = screen.getByRole('button', { name: /Gửi yêu cầu/i });
    fireEvent.click(fallbackBtn);

    await waitFor(() => {
      expect(submitSpy).toHaveBeenCalledTimes(1);
      const callArg = submitSpy.mock.calls[0][0];
      expect(callArg.original_description).toBe('Bóng đèn trần bị cháy');
      expect(callArg.preview_token).toBeNull();
    });
  });
});
