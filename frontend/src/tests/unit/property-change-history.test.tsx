import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { PropertyChangeHistory } from '@/features/properties/PropertyChangeHistory';
import { propertyApi } from '@/shared/api';

describe('PropertyChangeHistory', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  const renderHistory = () => {
    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    });

    return render(
      <QueryClientProvider client={queryClient}>
        <PropertyChangeHistory propertyId="property-1" />
      </QueryClientProvider>
    );
  };

  it('shows editor, timestamp and before/after values', async () => {
    vi.spyOn(propertyApi, 'listHistory').mockResolvedValue({
      items: [
        {
          id: 'change-1',
          property_id: 'property-1',
          changed_by_user_id: 'user-1',
          changed_by_email: 'landlord@smartrent.test',
          changed_at: '2026-12-14T07:00:00Z',
          changes: {
            name: { old_value: 'Nhà A', new_value: 'Nhà B' },
            status: { old_value: 'ACTIVE', new_value: 'INACTIVE' },
          },
        },
      ],
      page: 1,
      page_size: 10,
    });

    renderHistory();

    expect(await screen.findByText('landlord@smartrent.test đã chỉnh sửa thông tin'))
      .toBeInTheDocument();
    const changes = screen.getAllByRole('listitem');
    expect(changes[1]).toHaveTextContent('Tên nhà trọ');
    expect(changes[1]).toHaveTextContent('Nhà A');
    expect(changes[1]).toHaveTextContent('Nhà B');
    expect(changes[2]).toHaveTextContent('Trạng thái');
    expect(changes[2]).toHaveTextContent('Đang hoạt động');
    expect(changes[2]).toHaveTextContent('Ngừng hoạt động');
  });

  it('explains when there are no recorded changes', async () => {
    vi.spyOn(propertyApi, 'listHistory').mockResolvedValue({
      items: [],
      page: 1,
      page_size: 10,
    });

    renderHistory();

    expect(await screen.findByText(/Lịch sử chỉ bao gồm các chỉnh sửa từ khi/)).toBeInTheDocument();
  });

  it('shows a retryable error when history cannot be loaded', async () => {
    vi.spyOn(propertyApi, 'listHistory').mockRejectedValue(new Error('Request failed'));

    renderHistory();

    expect(await screen.findByText('Không tải được lịch sử chỉnh sửa')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Thử lại' })).toBeInTheDocument();
  });
});
