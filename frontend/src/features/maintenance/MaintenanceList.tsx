import { TechnicianAssignmentPanel } from '../technicians/TechnicianAssignmentPanel';
import { Link } from 'react-router-dom';
import { MaintenanceActions } from './MaintenanceActions';
import { MaintenanceAttachments } from './MaintenanceAttachments';
import { MaintenanceTimeline } from './MaintenanceTimeline';
import { MaintenanceWorkLogSection } from './MaintenanceWorkLogSection';
import React, { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { maintenanceApi } from '../../shared/api';
import { Maintenance, MaintenanceStatusUpdateRequest } from '../../shared/types';
import {
  Card,
  Button,
  Badge,
  Textarea,
  Dialog,
  Skeleton,
  EmptyState,
  ErrorState,
  Pagination,
} from '../../shared/components/ui';
import {
  formatDate,
  maintenanceCategoryMap,
  maintenancePriorityMap,
  maintenanceStatusMap,
} from '../../shared/utils/format';
import {
  Wrench,
} from 'lucide-react';

export const MaintenanceList: React.FC = () => {
  const [page, setPage] = useState(1);
  const [statusFilter, setStatusFilter] = useState<string>('');
  const [priorityFilter, setPriorityFilter] = useState<string>('');

  // Dialog states
  const [workLogRequest, setWorkLogRequest] = useState<Maintenance | null>(null);
  const [cancellingRequest, setCancellingRequest] = useState<Maintenance | null>(null);
  const [cancellationReason, setCancellationReason] = useState('');
  const [actionError, setActionError] = useState<string | null>(null);

  const queryClient = useQueryClient();

  // Query maintenance requests
  const {
    data: maintenanceData,
    isLoading,
    error,
    refetch,
  } = useQuery({
    queryKey: ['maintenance', 'landlord', page, statusFilter, priorityFilter],
    queryFn: () =>
      maintenanceApi.list({
        page,
        page_size: 10,
        status: statusFilter || undefined,
        priority: priorityFilter || undefined,
      }),
  });

  // Status update mutation
  const statusMutation = useMutation({
    mutationFn: ({ id, data }: { id: string; data: MaintenanceStatusUpdateRequest }) =>
      maintenanceApi.updateStatus(id, data),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['maintenance'] });
      setCancellingRequest(null);
      setCancellationReason('');
      setActionError(null);
    },
    onError: (err: any) => {
      setActionError(err.message || 'Không thể chuyển đổi trạng thái.');
    },
  });

  const handleConfirmCancel = () => {
    if (!cancellingRequest) return;
    if (!cancellationReason.trim()) {
      setActionError('Vui lòng nhập lý do hủy yêu cầu.');
      return;
    }
    statusMutation.mutate({
      id: cancellingRequest.id,
      data: {
        status: 'CANCELLED',
        cancellation_reason: cancellationReason.trim(),
      },
    });
  };



  if (error) {
    return (
      <ErrorState
        title="Lỗi tải danh sách yêu cầu sửa chữa"
        message="Không thể kết nối đến máy chủ. Vui lòng thử lại."
        onRetry={() => refetch()}
      />
    );
  }

  const requests = maintenanceData?.items ?? [];

  return (
    <div className="space-y-6">
      {/* Header */}
      <div>
        <h1 className="text-2xl text-ink">Quản lý sửa chữa & Bảo trì</h1>
        <p className="text-xs sm:text-sm text-ink-secondary mt-1">
          Hộp thư tiếp nhận các báo cáo sự cố từ khách thuê, phân loại ưu tiên và cập nhật tiến độ xử lý.
        </p>
      </div>

      {/* Filter Tabs */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-1.5 overflow-x-auto pb-1">
          {[
            { value: '', label: 'Tất cả' },
            { value: 'PENDING', label: 'Chờ tiếp nhận' },
            { value: 'PROCESSING', label: 'Đang xử lý' },
            { value: 'COMPLETED', label: 'Đã hoàn thành' },
            { value: 'CANCELLED', label: 'Đã hủy' },
          ].map((tab) => (
            <button
              key={tab.value}
              type="button"
              onClick={() => {
                setStatusFilter(tab.value);
                setPage(1);
              }}
              className={`px-3 py-1.5 rounded-control text-xs font-semibold whitespace-nowrap transition-colors ${
                statusFilter === tab.value
                  ? 'bg-primary-action text-primary-on-action shadow-sm'
                  : 'bg-surface border border-border text-ink-secondary hover:text-ink hover:bg-surface-subtle'
              }`}
            >
              {tab.label}
            </button>
          ))}
        </div>

        <div className="flex items-center gap-1.5">
          <span className="text-xs text-ink-muted">Mức ưu tiên:</span>
          {['', 'HIGH', 'MEDIUM', 'LOW'].map((p) => (
            <button
              key={p}
              type="button"
              onClick={() => {
                setPriorityFilter(p);
                setPage(1);
              }}
              className={`px-2.5 py-1 rounded-control text-xs font-medium transition-colors ${
                priorityFilter === p
                  ? 'bg-ink text-white'
                  : 'bg-surface border border-border text-ink-secondary hover:text-ink'
              }`}
            >
              {p === '' ? 'Tất cả' : p === 'HIGH' ? 'Khẩn cấp' : p === 'MEDIUM' ? 'Trung bình' : 'Thấp'}
            </button>
          ))}
        </div>
      </div>

      {actionError && (
        <div className="p-3 bg-status-error-soft text-status-error border border-status-error-border rounded-control text-xs font-medium">
          {actionError}
        </div>
      )}

      {/* Requests List */}
      {isLoading ? (
        <div className="space-y-3">
          {[1, 2, 3].map((i) => (
            <Skeleton key={i} className="h-28 w-full" />
          ))}
        </div>
      ) : requests.length === 0 ? (
        <EmptyState
          icon={<Wrench className="w-7 h-7 text-primary/60" />}
          title="Không có yêu cầu sửa chữa nào"
          description="Hiện tại không có báo cáo sự cố nào phù hợp với bộ lọc đã chọn."
        />
      ) : (
        <div className="space-y-3.5">
          {requests.map((item) => {
            const statusInfo = maintenanceStatusMap[item.status];
            const priorityInfo = item.priority ? maintenancePriorityMap[item.priority] : null;

            return (
              <Card key={item.id} hoverable className="p-4 sm:p-5">
                <div className="flex flex-col sm:flex-row sm:items-start sm:justify-between gap-4">
                  <div className="space-y-2 flex-1 min-w-0">
                    <div className="flex items-center gap-2.5 flex-wrap">
                      <span className="font-semibold text-ink text-sm sm:text-base">
                        {item.original_description}
                      </span>
                      <Badge variant={statusInfo.variant} size="sm" dot>
                        {statusInfo.label}
                      </Badge>
                      {priorityInfo && (
                        <Badge variant={priorityInfo.variant} size="sm">
                          {priorityInfo.label}
                        </Badge>
                      )}
                    </div>

                    <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-ink-secondary">
                      {item.category && (
                        <span>
                          Chuyên mục:{' '}
                          <strong className="text-ink">
                            {maintenanceCategoryMap[item.category]}
                          </strong>
                        </span>
                      )}
                      <span>•</span>
                      <span>Ngày gửi: {formatDate(item.created_at)}</span>
                      <span>•</span>
                      <span className="font-mono text-ink-muted">
                        Phòng: {item.room_id.substring(0, 8)}...
                      </span>
                    </div>

                    {item.cancellation_reason && (
                      <p className="text-xs text-status-error bg-status-error-soft/60 p-2 rounded-control border border-status-error-border">
                        Lý do hủy: {item.cancellation_reason}
                      </p>
                    )}
                  </div>

                </div>
                <div className="mt-3 flex justify-end">
                  <Button variant="outline" size="sm" onClick={() => setWorkLogRequest(item)}>
                    Nhật ký sửa chữa
                  </Button>
                </div>
                <TechnicianAssignmentPanel key={item.id} item={item} />
                <MaintenanceActions item={item} owner/>
                <Link className="text-link mt-3 inline-flex min-h-11 items-center text-sm" to={`/cases/maintenance_request/${item.id}`}>Mở hồ sơ & trao đổi</Link>
                <MaintenanceAttachments id={item.id}/>
                <MaintenanceTimeline id={item.id}/>
              </Card>
            );
          })}
        </div>
      )}

      {/* Pagination */}
      <Pagination
        currentPage={page}
        pageSize={10}
        totalItems={requests.length}
        onPageChange={(p) => setPage(p)}
      />

      {/* Cancel Reason Dialog */}
      <Dialog
        isOpen={!!cancellingRequest}
        onClose={() => setCancellingRequest(null)}
        title="Hủy yêu cầu sửa chữa"
        description="Vui lòng nêu rõ lý do hủy để thông báo đến khách thuê."
        maxWidth="sm"
      >
        <div className="space-y-4">
          <Textarea
            label="Lý do hủy (Bắt buộc)"
            placeholder="Ví dụ: Thiết bị do khách tự ý tháo lắp / Đã hẹn lịch kiểm tra nhưng khách vắng nhà..."
            value={cancellationReason}
            onChange={(e) => setCancellationReason(e.target.value)}
            rows={3}
            maxCharacters={500}
            required
            autoFocus
          />

          <div className="flex justify-end gap-2.5 pt-2">
            <Button
              type="button"
              variant="outline"
              onClick={() => setCancellingRequest(null)}
              disabled={statusMutation.isPending}
            >
              Quay lại
            </Button>
            <Button
              type="button"
              variant="danger"
              onClick={handleConfirmCancel}
              isLoading={statusMutation.isPending}
            >
              Xác nhận hủy
            </Button>
          </div>
        </div>
      </Dialog>

      {workLogRequest && (
        <Dialog
          isOpen={true}
          onClose={() => setWorkLogRequest(null)}
          title="Nhật ký sửa chữa"
          description={workLogRequest.original_description}
          maxWidth="lg"
        >
          <MaintenanceWorkLogSection
            key={workLogRequest.id}
            maintenanceRequestId={workLogRequest.id}
            canAdd={true}
          />
        </Dialog>
      )}
    </div>
  );
};
