import { useLocation, Link } from 'react-router-dom';
import { MaintenanceTimeline } from './MaintenanceTimeline';
import React, { useEffect, useRef, useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {apiClient} from '../../shared/api/client';
import { maintenanceApi, contractApi, mediaApi } from '../../shared/api';
import {
  Maintenance,
  MaintenanceCreateRequest,
  MediaFile,
  MaintenanceCategory,
  MaintenancePriority,
  MaintenancePreviewResponse,
} from '../../shared/types';
import {
  Card,
  Button,
  Badge,
  Textarea,
  Select,
  Dialog,
  Skeleton,
  EmptyState,
  ErrorState,
  Pagination,
  ImageUploader,
} from '../../shared/components/ui';
import {
  formatDate,
  maintenanceCategoryMap,
  maintenancePriorityMap,
  maintenanceStatusMap,
} from '../../shared/utils/format';
import {
  AlertTriangle,
  Wrench,
  Plus,
  Send,
} from 'lucide-react';

export const TenantMaintenance: React.FC = () => {
  const location=useLocation();
  const draftApplied=useRef(false);
  const [page, setPage] = useState(1);
  const [isCreateOpen, setIsCreateOpen] = useState(false);
  const [selectedDetail, setSelectedDetail] = useState<Maintenance | null>(null);

  const [selectedRoomId, setSelectedRoomId] = useState('');
  const [description, setDescription] = useState('');
  const [category,setCategory]=useState<MaintenanceCategory>('OTHER');
  const [priority,setPriority]=useState<MaintenancePriority>('MEDIUM');
  const [uploadedFiles, setUploadedFiles] = useState<MediaFile[]>([]);
  const submission=useRef({input:'',key:crypto.randomUUID()});
  const [preview,setPreview]=useState<MaintenancePreviewResponse|null>(null);
  const [previewBusy,setPreviewBusy]=useState(false);
  const caps=useQuery({queryKey:['runtime-capabilities'],queryFn:()=>apiClient<{ai_enabled:boolean}>('/api/runtime-capabilities')});
  const [formError, setFormError] = useState<string | null>(null);

  const queryClient = useQueryClient();

  // Query tenant's active contracts to determine their room
  const { data: contractsData } = useQuery({
    queryKey: ['contracts', 'for-maintenance', location.state?.utilityDraft?.roomId],
    queryFn: () => contractApi.list({ status: 'ACTIVE', room_id: location.state?.utilityDraft?.roomId, page: 1, page_size: 100 }),
    enabled: isCreateOpen||!!location.state?.utilityDraft,
  });

  useEffect(()=>{
    const draft=location.state?.utilityDraft;
    if(draftApplied.current || !draft || !contractsData?.items.some(c=>c.room_id===draft.roomId))return;
    draftApplied.current=true;
    setSelectedRoomId(draft.roomId);
    setDescription(typeof draft.description==='string'?draft.description.slice(0,4000):'');
    setCategory(['PLUMBING','ELECTRICITY'].includes(draft.category)?draft.category:'OTHER');
    setIsCreateOpen(true);
  },[contractsData,location.state]);

  React.useEffect(() => {
    if (contractsData?.items && contractsData.items.length > 0 && !selectedRoomId) {
      setSelectedRoomId(contractsData.items[0].room_id);
    }
  }, [contractsData, selectedRoomId]);

  // Query maintenance requests
  const {
    data: maintenanceData,
    isLoading,
    error,
    refetch,
  } = useQuery({
    queryKey: ['maintenance', 'tenant-view', page],
    queryFn: () => maintenanceApi.list({ page, page_size: 10 }),
  });

  const { data: detailMedia } = useQuery({
    queryKey: ['media', 'MAINTENANCE', selectedDetail?.id],
    queryFn: () => mediaApi.list('MAINTENANCE', selectedDetail!.id),
    enabled: !!selectedDetail?.id,
  });

  // Submit maintenance mutation
  const submitMutation = useMutation({
    mutationFn: (data: MaintenanceCreateRequest) => maintenanceApi.submit(data),
    onSuccess: (created) => {
      setSelectedDetail(created);
      queryClient.invalidateQueries({ queryKey: ['maintenance'] });
      setIsCreateOpen(false);
      resetWorkflow();
    },
    onError: (err: any) => {
      if (err.status === 409) {
        setFormError('Yêu cầu đã được gửi trước đó hoặc có xung đột dữ liệu.');
      } else {
        setFormError(err.message || 'Không thể tạo yêu cầu sửa chữa.');
      }
    },
  });

  const resetWorkflow = () => {
    setSelectedRoomId('');
    setDescription('');
    setUploadedFiles([]);
    setFormError(null);setPreview(null);
  };

  const handleOpenCreate = () => {
    resetWorkflow();
    // Default to the first active contract's room
    if (contractsData?.items?.length) {
      setSelectedRoomId(contractsData.items[0].room_id);
    }
    setIsCreateOpen(true);
  };

  // Safe manual fallback submit (without AI)
  const handleManualFallbackSubmit = () => {
    if (!selectedRoomId || !description.trim()) {
      setFormError('Vui lòng chọn phòng và mô tả sự cố.');
      return;
    }
    const input=JSON.stringify([selectedRoomId,description,category,priority]);
    if(input!==submission.current.input)submission.current={input,key:crypto.randomUUID()};
    const submissionKey = submission.current.key;
    submitMutation.mutate({
      room_id: selectedRoomId,
      original_description: description,
      submission_key: submissionKey,
      preview_token: null,
      category,priority,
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
  const contracts = contractsData?.items ?? [];

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-ink">Yêu cầu sửa chữa</h1>
          <p className="text-xs sm:text-sm text-ink-secondary mt-1">
            Gửi sự cố hoặc phản ánh để chủ trọ tiếp nhận và xử lý.
          </p>
        </div>
        <Button
          variant="primary"
          leftIcon={<Plus className="w-4 h-4" />}
          onClick={handleOpenCreate}
        >
          Báo sự cố mới
        </Button>
      </div>

      {/* Requests Listing */}
      {isLoading ? (
        <div className="space-y-3">
          {[1, 2, 3].map((i) => (
            <Skeleton key={i} className="h-28 w-full" />
          ))}
        </div>
      ) : requests.length === 0 ? (
        <EmptyState
          icon={<Wrench className="w-7 h-7 text-primary/60" />}
          title="Chưa có yêu cầu sửa chữa nào"
          description="Khi có sự cố về điện, nước, điều hòa hay thiết bị trong phòng, bạn có thể tạo yêu cầu tại đây."
          actionLabel="Tạo yêu cầu sửa chữa"
          onAction={handleOpenCreate}
        />
      ) : (
        <div className="space-y-3">
          {requests.map((item) => {
            const statusInfo = maintenanceStatusMap[item.status];
            const priorityInfo = item.priority ? maintenancePriorityMap[item.priority] : null;

            return (
              <Card
                key={item.id}
                hoverable
                className="p-4 sm:p-5 cursor-pointer"
                onClick={() => setSelectedDetail(item)}
              >
                <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
                  <div className="space-y-2 min-w-0">
                    <div className="flex items-center gap-2.5 flex-wrap">
                      <span className="font-semibold text-ink text-sm sm:text-base line-clamp-1">
                        {item.original_description}
                      </span>
                      <Badge variant={statusInfo.variant} size="sm" dot>
                        {statusInfo.label}
                      </Badge>
                    </div>

                    <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-ink-secondary">
                      {item.category && (
                        <span className="font-medium text-ink">
                          {maintenanceCategoryMap[item.category]}
                        </span>
                      )}
                      {priorityInfo && (
                        <>
                          <span>•</span>
                          <Badge variant={priorityInfo.variant} size="sm">
                            Độ ưu tiên: {priorityInfo.label}
                          </Badge>
                        </>
                      )}
                      <span>•</span>
                      <span>Báo lúc: {formatDate(item.created_at)}</span>
                    </div>

                    {item.ai_summary && (
                      <p className="text-xs text-primary bg-primary-soft/40 p-2 rounded-control border border-primary/20 line-clamp-1">
                        ✨ Tóm tắt: {item.ai_summary}
                      </p>
                    )}
                  </div>

                  <span className="text-xs font-semibold text-primary hover:underline shrink-0">
                    Chi tiết &rarr;
                  </span>
                </div>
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

      {/* Create / AI Preview Modal */}
      <Dialog
        isOpen={isCreateOpen}
        onClose={() => setIsCreateOpen(false)}
        title="Báo sự cố hoặc phản ánh"
        maxWidth="lg"
      >
          <form onSubmit={(e) => { e.preventDefault(); handleManualFallbackSubmit(); }} className="space-y-4">
            {formError && (
              <div className="p-3 bg-status-error-soft text-status-error border border-status-error-border rounded-control text-xs">
                {formError}
              </div>
            )}

            <Select
              label="Chọn phòng gặp sự cố"
              value={selectedRoomId}
              onChange={(e) => setSelectedRoomId(e.target.value)}
              options={contracts.map((c) => ({
                value: c.room_id,
                label: `Phòng thuê (HĐ #${c.id.substring(0, 8)})`,
              }))}
              placeholder="Chọn một phòng trọ"
              required
            />

            <Textarea
              label="Mô tả sự cố chi tiết"
              placeholder="Ví dụ: Vòi nước bồn rửa mặt bị rỉ nước liên tục từ tối qua, cần thợ kiểm tra gấp..."
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              rows={4}
              required
              maxCharacters={5000}
              helperText="Mô tả rõ vị trí, tình trạng và thời điểm xảy ra để chủ trọ xử lý."
            />

            <div className="grid gap-4 sm:grid-cols-2"><Select label="Loại vấn đề" value={category} onChange={e=>setCategory(e.target.value as MaintenanceCategory)} options={Object.entries(maintenanceCategoryMap).map(([value,label])=>({value,label}))}/><Select label="Mức độ ưu tiên" value={priority} onChange={e=>setPriority(e.target.value as MaintenancePriority)} options={Object.entries(maintenancePriorityMap).map(([value,state])=>({value,label:state.label}))}/></div>
            {caps.data?.ai_enabled&&<div className="space-y-3 rounded-control border border-border p-4"><p className="text-sm">AI đọc mô tả bạn nhập để đề xuất. Kiểm tra rồi chọn áp dụng; gửi yêu cầu là bước riêng.</p><Button type="button" variant="outline" isLoading={previewBusy} disabled={!description.trim()||!selectedRoomId} onClick={async()=>{setPreviewBusy(true);setFormError(null);try{setPreview(await maintenanceApi.preview({room_id:selectedRoomId,original_description:description}));}catch(e){setFormError(e instanceof Error?e.message:'AI chưa khả dụng. Bạn vẫn có thể gửi thủ công.');}finally{setPreviewBusy(false);}}}>Gợi ý loại vấn đề và thông tin cần bổ sung</Button>{preview&&<div className="space-y-3 text-sm">{preview.classification?<><p>{preview.classification.summary}</p>{preview.classification.missing_information.map((x,i)=><p key={i}>Cần bổ sung: {x}</p>)}<Button type="button" variant="outline" disabled={preview.original_description!==description||preview.room_id!==selectedRoomId} onClick={()=>{setCategory(preview.classification!.category);setPriority(preview.classification!.priority);}}>Áp dụng loại và mức ưu tiên đề xuất</Button></>:<p role="status">AI chưa trả được gợi ý hợp lệ. Nội dung vẫn được giữ để gửi thủ công.</p>}</div>}</div>}
            <p className="text-sm text-ink-secondary">Sau khi gửi yêu cầu, bạn có thể thêm ảnh vào hồ sơ sự cố.</p>

            <div className="flex justify-end gap-3 pt-3">
              <Button type="button" variant="outline" onClick={() => setIsCreateOpen(false)}>Hủy</Button>
              <Button type="submit" isLoading={submitMutation.isPending} leftIcon={<Send className="w-4 h-4" />}>Gửi yêu cầu</Button>
            </div>
          </form>
      </Dialog>

      {/* Request Details View Dialog */}
      {selectedDetail && (
        <Dialog
          isOpen={true}
          onClose={() => setSelectedDetail(null)}
          title="Chi tiết yêu cầu sửa chữa"
          maxWidth="md"
        >
          <div className="space-y-4">
            <div className="flex items-center justify-between pb-3 border-b border-border">
              <Badge variant={maintenanceStatusMap[selectedDetail.status].variant} size="md" dot>
                {maintenanceStatusMap[selectedDetail.status].label}
              </Badge>
              <span className="text-xs text-ink-muted">
                {formatDate(selectedDetail.created_at)}
              </span>
            </div>

            <div className="space-y-1">
              <span className="text-xs text-ink-muted block uppercase font-semibold">
                Nội dung báo hỏng
              </span>
              <p className="text-sm text-ink bg-surface-subtle p-3 rounded-control border border-border">
                {selectedDetail.original_description}
              </p>
            </div>

            <ImageUploader targetType="MAINTENANCE" targetId={selectedDetail.id} files={detailMedia??uploadedFiles} onFileUploaded={()=>queryClient.invalidateQueries({queryKey:['media','MAINTENANCE',selectedDetail.id]})} onFileDeleted={()=>queryClient.invalidateQueries({queryKey:['media','MAINTENANCE',selectedDetail.id]})} maxFiles={4}/>
            <Link className="text-link inline-flex min-h-11 items-center" to={`/cases/maintenance_request/${selectedDetail.id}`}>Mở hồ sơ để phản hồi kết quả và trao đổi</Link>
            <MaintenanceTimeline id={selectedDetail.id}/>

            {selectedDetail.cancellation_reason && (
              <div className="space-y-1">
                <span className="text-xs text-status-error font-bold flex items-center gap-1.5">
                  <AlertTriangle className="w-3.5 h-3.5" />
                  Lý do hủy yêu cầu
                </span>
                <p className="text-xs text-status-error bg-status-error-soft p-2.5 rounded-control border border-status-error-border">
                  {selectedDetail.cancellation_reason}
                </p>
              </div>
            )}

            <div className="pt-3 border-t border-border flex justify-end">
              <Button variant="outline" size="sm" onClick={() => setSelectedDetail(null)}>
                Đóng
              </Button>
            </div>
          </div>
        </Dialog>
      )}
    </div>
  );
};
