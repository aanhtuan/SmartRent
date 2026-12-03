import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import {MemoryRouter} from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { TenantMaintenance } from '@/features/maintenance/TenantMaintenance';
import { maintenanceApi, contractApi, roomApi } from '@/shared/api';

vi.mock('@/shared/context/AuthContext', () => ({ useAuth: () => ({ user: { id: 'tenant-1', role: 'TENANT' } }) }));

describe('Tenant Maintenance Internal Workflow', () => {
  let queryClient: QueryClient;

  beforeEach(() => {
    queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    });
    vi.restoreAllMocks();
    queryClient.setQueryData(['runtime-capabilities', 'tenant-1'], {ai_enabled: false});
    vi.spyOn(roomApi, 'get').mockImplementation(async id => ({id, property_id: 'property-1', room_code: id === 'room-101' ? '101' : '202', status: 'OCCUPIED'}));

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

    expect(await screen.findByLabelText('Phòng đang ở')).toHaveValue('Phòng 101');
    expect(screen.queryByLabelText(/Chọn phòng gặp sự cố/i)).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText(/Mô tả sự cố chi tiết/i), {
      target: { value: 'Bóng đèn trần bị cháy' },
    });

    // Click safe manual fallback button
    const fallbackBtn = screen.getByRole('button', { name: /Gửi yêu cầu/i });
    fireEvent.click(fallbackBtn);

    await waitFor(() => {
      expect(submitSpy).toHaveBeenCalledTimes(1);
      const callArg = submitSpy.mock.calls[0][0];
      expect(callArg.room_id).toBe('room-101');
      expect(callArg.original_description).toBe('Bóng đèn trần bị cháy');
      expect(callArg.preview_token).toBeNull();
    });
  });
  it('does not choose an arbitrary room when multiple rooms are rented', async () => {
    vi.mocked(contractApi.list).mockResolvedValue({items: ['101', '202'].map(code => ({
      id: `contract-${code}`, tenant_profile_id: 'tenant-1', room_id: `room-${code}`,
      start_date: '2026-01-01', end_date: '2026-12-31', status: 'ACTIVE' as const,
    })), page: 1, page_size: 100});
    renderComponent();
    fireEvent.click(screen.getByRole('button', {name: 'Báo sự cố mới'}));
    const rooms = await screen.findByLabelText(/Chọn phòng gặp sự cố/);
    expect(rooms).toHaveValue('');
    fireEvent.change(screen.getByLabelText(/Mô tả sự cố chi tiết/), {target: {value: 'Đèn bị hỏng'}});
    expect(screen.getByRole('button', {name: 'Gửi yêu cầu'})).toBeDisabled();
    fireEvent.change(rooms, {target: {value: 'room-202'}});
    await screen.findByRole('option', {name: 'Phòng 202'});
    expect(screen.getByRole('button', {name: 'Gửi yêu cầu'})).toBeEnabled();
  });

  it('keeps manual input and blocks submission when tenancy lookup fails', async () => {
    vi.mocked(contractApi.list).mockRejectedValue(new Error('offline'));
    const submit = vi.spyOn(maintenanceApi, 'submit');
    renderComponent();
    fireEvent.click(screen.getByRole('button', {name: 'Báo sự cố mới'}));
    fireEvent.change(screen.getByLabelText(/Mô tả sự cố chi tiết/), {target: {value: 'Đèn bị hỏng'}});
    await screen.findByText(/Chưa tải được phòng đang thuê/);
    expect(screen.getByLabelText(/Mô tả sự cố chi tiết/)).toHaveValue('Đèn bị hỏng');
    expect(screen.getByRole('button', {name: 'Gửi yêu cầu'})).toBeDisabled();
    expect(submit).not.toHaveBeenCalled();
    vi.mocked(contractApi.list).mockResolvedValue({items: [], page: 1, page_size: 100});
    fireEvent.click(screen.getByRole('button', {name: 'Tải lại phòng'}));
    await screen.findByText(/Chưa có hợp đồng đang thuê/);
    expect(screen.getByRole('button', {name: 'Gửi yêu cầu'})).toBeDisabled();
  });

  const aiResult = (description: string) => ({
    room_id: 'room-101', original_description: description,
    ai_classification_status: 'NEEDS_INFORMATION' as const,
    classification: {category: 'PLUMBING' as const, priority: 'HIGH' as const, summary: 'Vòi nước bị rò.', missing_information: ['Nước rò ở vị trí nào?'], confidence: 0.8},
    preview_token: 'fixture', expires_at: new Date(Date.now() + 600000).toISOString(),
  });

  it('shows useful AI suggestions and applies them only on explicit choice without sending', async () => {
    queryClient.setQueryData(['runtime-capabilities', 'tenant-1'], {ai_enabled: true});
    const preview = vi.spyOn(maintenanceApi, 'preview').mockResolvedValue(aiResult('Vòi nước bị rò'));
    const submit = vi.spyOn(maintenanceApi, 'submit');
    renderComponent();
    fireEvent.click(screen.getByRole('button', {name: 'Báo sự cố mới'}));
    await screen.findByDisplayValue('Phòng 101');
    expect(screen.getByRole('button', {name: 'Phân tích với AI'})).toBeDisabled();
    expect(screen.getByText(/Nhập mô tả sự cố ở trên/)).toBeInTheDocument();
    expect(preview).not.toHaveBeenCalled();
    fireEvent.change(screen.getByLabelText(/Mô tả sự cố chi tiết/), {target: {value: 'Vòi nước bị rò'}});
    fireEvent.click(screen.getByRole('button', {name: 'Phân tích với AI'}));
    await screen.findByText('Loại sự cố đề xuất');
    expect(screen.getByText('Nước / Vệ sinh', {selector: 'dd'})).toBeInTheDocument();
    expect(screen.getByText('Khẩn cấp', {selector: 'dd'})).toBeInTheDocument();
    expect(screen.getByText('Nước rò ở vị trí nào?')).toBeInTheDocument();
    expect(screen.getByLabelText('Loại vấn đề')).toHaveValue('OTHER');
    fireEvent.click(screen.getByRole('button', {name: 'Áp dụng loại và mức ưu tiên đề xuất'}));
    expect(screen.getByLabelText('Loại vấn đề')).toHaveValue('PLUMBING');
    expect(screen.getByLabelText('Mức độ ưu tiên')).toHaveValue('HIGH');
    expect(screen.getByLabelText(/Mô tả sự cố chi tiết/)).toHaveValue('Vòi nước bị rò');
    expect(submit).not.toHaveBeenCalled();
    expect(preview).toHaveBeenCalledTimes(1);
  });

  it('discards a slow preview after the description changes', async () => {
    queryClient.setQueryData(['runtime-capabilities', 'tenant-1'], {ai_enabled: true});
    let resolve!: (value: ReturnType<typeof aiResult>) => void;
    vi.spyOn(maintenanceApi, 'preview').mockImplementation(() => new Promise(done => {resolve = done;}));
    renderComponent();
    fireEvent.click(screen.getByRole('button', {name: 'Báo sự cố mới'}));
    await screen.findByDisplayValue('Phòng 101');
    fireEvent.change(screen.getByLabelText(/Mô tả sự cố chi tiết/), {target: {value: 'Vòi nước bị rò'}});
    fireEvent.click(screen.getByRole('button', {name: 'Phân tích với AI'}));
    fireEvent.change(screen.getByLabelText(/Mô tả sự cố chi tiết/), {target: {value: 'Đèn bị hỏng'}});
    resolve(aiResult('Vòi nước bị rò'));
    await waitFor(() => expect(screen.getByRole('button', {name: 'Phân tích với AI'})).toBeEnabled());
    expect(screen.queryByText('Loại sự cố đề xuất')).not.toBeInTheDocument();
    expect(screen.getByLabelText(/Mô tả sự cố chi tiết/)).toHaveValue('Đèn bị hỏng');
  });

  it('explains unavailable AI while keeping manual submission available', async () => {
    queryClient.setQueryData(['runtime-capabilities', 'tenant-1'], {ai_enabled: true});
    vi.spyOn(maintenanceApi, 'preview').mockResolvedValue({...aiResult('Đèn bị hỏng'), classification: null, ai_classification_status: 'UNAVAILABLE'});
    renderComponent();
    fireEvent.click(screen.getByRole('button', {name: 'Báo sự cố mới'}));
    await screen.findByDisplayValue('Phòng 101');
    fireEvent.change(screen.getByLabelText(/Mô tả sự cố chi tiết/), {target: {value: 'Đèn bị hỏng'}});
    fireEvent.click(screen.getByRole('button', {name: 'Phân tích với AI'}));
    await screen.findByText(/Dịch vụ AI đang tạm thời không khả dụng/);
    expect(screen.getByLabelText(/Mô tả sự cố chi tiết/)).toHaveValue('Đèn bị hỏng');
    expect(screen.getByRole('button', {name: 'Gửi yêu cầu'})).toBeEnabled();
  });

});
