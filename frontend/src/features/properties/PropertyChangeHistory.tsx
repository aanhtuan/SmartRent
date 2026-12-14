import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Clock3, History } from 'lucide-react';
import { propertyApi } from '../../shared/api';
import { PropertyChangeField, PropertyChangeHistoryEntry } from '../../shared/types';
import { formatDateTime, propertyStatusMap } from '../../shared/utils/format';
import { Card, ErrorState, Pagination, Skeleton } from '../../shared/components/ui';

const PAGE_SIZE = 10;

const fieldLabels: Record<PropertyChangeField, string> = {
  name: 'Tên nhà trọ',
  address: 'Địa chỉ',
  status: 'Trạng thái',
};

const formatValue = (field: PropertyChangeField, value: string): string => {
  if (field === 'status' && (value === 'ACTIVE' || value === 'INACTIVE')) {
    return propertyStatusMap[value].label;
  }
  return value;
};

const HistoryEntry: React.FC<{ entry: PropertyChangeHistoryEntry }> = ({ entry }) => (
  <li className="relative border-l border-border pl-5 pb-6 last:pb-0">
    <span className="absolute -left-[7px] top-1 h-3 w-3 rounded-full border-2 border-primary bg-surface" />
    <div className="flex flex-col gap-1 sm:flex-row sm:items-center sm:justify-between">
      <p className="text-sm font-semibold text-ink">
        {entry.changed_by_email} đã chỉnh sửa thông tin
      </p>
      <time
        className="flex items-center gap-1.5 text-xs text-ink-muted"
        dateTime={entry.changed_at}
      >
        <Clock3 className="h-3.5 w-3.5" />
        {formatDateTime(entry.changed_at)}
      </time>
    </div>
    <ul className="mt-3 space-y-2">
      {(['name', 'address', 'status'] as const).map((field) => {
        const change = entry.changes[field];
        if (!change) return null;
        return (
          <li key={field} className="rounded-control bg-surface-subtle px-3 py-2 text-xs">
            <span className="font-semibold text-ink">{fieldLabels[field]}:</span>
            <span className="ml-1 text-ink-secondary">
              {formatValue(field, change.old_value)} <span aria-hidden="true">→</span>{' '}
              {formatValue(field, change.new_value)}
            </span>
          </li>
        );
      })}
    </ul>
  </li>
);

export const PropertyChangeHistory: React.FC<{ propertyId: string }> = ({ propertyId }) => {
  const [page, setPage] = useState(1);
  const { data, isLoading, error, refetch } = useQuery({
    queryKey: ['property-history', propertyId, page],
    queryFn: () => propertyApi.listHistory(propertyId, { page, page_size: PAGE_SIZE }),
    enabled: Boolean(propertyId),
  });

  return (
    <Card>
      <div className="mb-4 flex items-center gap-2">
        <History className="h-5 w-5 text-primary" />
        <h2 className="text-lg font-semibold text-ink">Lịch sử chỉnh sửa</h2>
      </div>

      {isLoading ? (
        <div className="space-y-3" aria-label="Đang tải lịch sử">
          <Skeleton className="h-20 w-full" />
          <Skeleton className="h-20 w-full" />
        </div>
      ) : error ? (
        <ErrorState
          title="Không tải được lịch sử chỉnh sửa"
          message="Vui lòng thử lại sau."
          onRetry={() => void refetch()}
        />
      ) : data?.items.length || page > 1 ? (
        <>
          {data?.items.length ? (
            <ol className="ml-1">
              {data.items.map((entry) => (
                <HistoryEntry key={entry.id} entry={entry} />
              ))}
            </ol>
          ) : (
            <p className="text-sm text-ink-secondary">Không còn lịch sử trên trang này.</p>
          )}
          <Pagination
            currentPage={page}
            pageSize={PAGE_SIZE}
            totalItems={data?.items.length ?? 0}
            onPageChange={setPage}
          />
        </>
      ) : (
        <p className="rounded-control bg-surface-subtle p-4 text-sm text-ink-secondary">
          Chưa có thay đổi nào được ghi nhận. Lịch sử chỉ bao gồm các chỉnh sửa từ khi tính năng
          này được triển khai.
        </p>
      )}
    </Card>
  );
};
