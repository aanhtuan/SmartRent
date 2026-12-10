import { AiContent, AiList } from '../contextual-ai/AiContent';
import {useAuth} from '../../shared/context/AuthContext';
import { useLocation, Link } from 'react-router-dom';
import { MaintenanceTimeline } from './MaintenanceTimeline';
import { MaintenanceWorkLogSection } from './MaintenanceWorkLogSection';
import React, { useEffect, useRef, useState } from 'react';
import { useQuery, useQueries, useMutation, useQueryClient } from '@tanstack/react-query';
import {apiClient} from '../../shared/api/client';
import { maintenanceApi, contractApi, mediaApi, roomApi } from '../../shared/api';
import {
  Maintenance,
  MaintenanceCreateRequest,
  MediaFile,
  MaintenanceCategory,
  MaintenancePriority,
  MaintenancePreviewResponse,
  Contract,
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
  Sparkles,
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
  const previewGeneration=useRef(0);
  const {user}=useAuth();
  useEffect(()=>{if(!preview)return;const timer=setTimeout(()=>setPreview(null),Math.max(0,Date.parse(preview.expires_at)-Date.now()));return()=>clearTimeout(timer);},[preview]);
  const caps=useQuery({queryKey:['runtime-capabilities',user?.id],queryFn:()=>apiClient<{ai_enabled:boolean}>('/api/runtime-capabilities')});
  const [formError, setFormError] = useState<string | null>(null);

  const queryClient = useQueryClient();

  // Query tenant's active contracts to determine their room
  const contractsQuery = useQuery({
    queryKey: ['contracts', 'for-maintenance', user?.id],
    queryFn: async () => {
      const items: Contract[] = [];
      for (let page = 1; ; page++) {
        const result = await contractApi.list({status: 'ACTIVE', page, page_size: 100});
        items.push(...result.items);
        if (result.items.length < 100) return items;
      }
    },
    enabled: !!user?.id && (isCreateOpen||!!location.state?.utilityDraft),
  });
  const contracts = contractsQuery.data;
  const roomIds = [...new Set(contracts?.map(contract => contract.room_id) ?? [])];
  const roomId = roomIds.length === 1 ? roomIds[0] : roomIds.includes(selectedRoomId) ? selectedRoomId : '';
  const roomReady = contractsQuery.isSuccess && !contractsQuery.isFetching && !!roomId;
  const roomDetails = useQueries({queries: roomIds.map(id => ({
    queryKey: ['maintenance-room', user?.id, id],
    queryFn: () => roomApi.get(id),
    enabled: isCreateOpen,
    retry: false,
  }))});
  const roomOptions = roomIds.map((id, index) => ({
    value: id,
    label: roomDetails[index]?.data?.room_code
      ? `Phòng ${roomDetails[index].data.room_code}`
      : `Phòng thuê (HĐ #${contracts?.find(contract => contract.room_id === id)?.id.slice(0, 8)})`,
  }));
  const previewScope=JSON.stringify([user?.id,roomId,roomReady,description,isCreateOpen]);
  const previewScopeRef=useRef(previewScope);previewScopeRef.current=previewScope;
  useEffect(()=>{setPreview(null);previewGeneration.current++;setPreviewBusy(false);},[previewScope]);

  useEffect(()=>{
    const draft=location.state?.utilityDraft;
    if(draftApplied.current || !draft || !contracts?.some(c=>c.room_id===draft.roomId))return;
    draftApplied.current=true;
    setSelectedRoomId(draft.roomId);
    setDescription(typeof draft.description==='string'?draft.description.slice(0,4000):'');
    setCategory(['PLUMBING','ELECTRICITY'].includes(draft.category)?draft.category:'OTHER');
    setIsCreateOpen(true);
  },[contracts,location.state]);

  // Query maintenance requests
  const {
    data: maintenanceData,
    isLoading,
    error,
    refetch,
  } = useQuery({
    queryKey: ['maintenance', 'tenant-view', user?.id, page],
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
    setCategory('OTHER');
    setPriority('MEDIUM');
    setUploadedFiles([]);
    setFormError(null);setPreview(null);
  };

  const handleOpenCreate = () => {
    resetWorkflow();
    setIsCreateOpen(true);
  };

  // Safe manual fallback submit (without AI)
  const handleManualFallbackSubmit = () => {
    if (!roomReady || !description.trim()) {
      setFormError('Vui lòng chọn phòng và mô tả sự cố.');
      return;
    }
    const input=JSON.stringify([roomId,description,category,priority]);
    if(input!==submission.current.input)submission.current={input,key:crypto.randomUUID()};
    const submissionKey = submission.current.key;
    submitMutation.mutate({
      room_id: roomId,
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

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl text-ink">Hồ sơ sửa chữa</h1>
          <p className="text-xs sm:text-sm text-ink-secondary mt-1">
            Xem các yêu cầu đã gửi, mở hồ sơ để theo dõi lịch sửa, trao đổi và xác nhận kết quả.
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
                      <div className="min-w-0 space-y-1 border-t border-border pt-2"><p className="text-xs font-medium text-ink-secondary">Tóm tắt AI</p><div className="line-clamp-2"><AiContent text={item.ai_summary}/></div></div>
                    )}
                  </div>

                  <div className="flex shrink-0 flex-wrap items-center gap-3">
                    <Button variant="outline" size="sm" onClick={(event) => { event.stopPropagation(); setSelectedDetail(item); }}>
                      Xem nhanh
                    </Button>
                    <Link
                      to={`/cases/maintenance_request/${item.id}`}
                      onClick={(event) => event.stopPropagation()}
                      className="text-link inline-flex min-h-11 items-center text-sm font-semibold"
                    >
                      Mở hồ sơ &rarr;
                    </Link>
                  </div>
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

            {contractsQuery.isPending || contractsQuery.isFetching ? (
              <p role="status" className="text-sm text-ink-secondary">Đang xác định phòng đang thuê…</p>
            ) : contractsQuery.isError ? (
              <div role="alert" className="space-y-2 text-sm text-status-error">
                <p>Chưa tải được phòng đang thuê. Nội dung bạn nhập vẫn được giữ.</p>
                <Button type="button" variant="outline" onClick={() => contractsQuery.refetch()}>Tải lại phòng</Button>
              </div>
            ) : roomOptions.length === 1 ? (
              <div className="space-y-1.5">
                <label htmlFor="maintenance-current-room" className="block text-sm font-medium text-ink-secondary">Phòng đang ở</label>
                <input id="maintenance-current-room" readOnly value={roomOptions[0].label} className="w-full h-11 px-3.5 rounded-control border border-border bg-surface-subtle text-ink" />
                <p className="text-xs text-ink-muted">Đã xác định từ hợp đồng đang thuê của bạn.</p>
              </div>
            ) : roomOptions.length > 1 ? <Select
              label="Chọn phòng gặp sự cố"
              value={roomId}
              onChange={(e) => setSelectedRoomId(e.target.value)}
              options={roomOptions}
              placeholder="Chọn một phòng trọ"
              helperText="Bạn đang thuê nhiều phòng. Chọn phòng cần báo sự cố."
              required
            /> : <p role="status" className="text-sm text-ink-secondary">Chưa có hợp đồng đang thuê để báo sự cố. Vui lòng kiểm tra hợp đồng hoặc liên hệ chủ trọ.</p>}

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
            {caps.data?.ai_enabled && (
              <section aria-label="AI hỗ trợ báo sự cố" className="space-y-3 rounded-control border border-primary/20 bg-primary-soft/20 p-4">
                <h3 className="flex items-center gap-2 font-semibold text-primary"><Sparkles className="h-4 w-4 text-primary" />AI hỗ trợ báo sự cố</h3>
                <p className="text-sm text-ink-secondary">Từ mô tả của bạn, AI gợi ý loại sự cố, mức độ ưu tiên, tóm tắt và hỏi thêm thông tin còn thiếu để chủ trọ dễ xử lý.</p>
                <Button type="button" variant="outline" isLoading={previewBusy} disabled={!description.trim() || !roomReady} onClick={async () => {
                  const generation = ++previewGeneration.current, scope = previewScope;
                  setPreviewBusy(true); setPreview(null); setFormError(null);
                  try {
                    const result = await maintenanceApi.preview({room_id: roomId, original_description: description});
                    if (generation === previewGeneration.current && previewScopeRef.current === scope) setPreview(result);
                  } catch {
                    if (generation === previewGeneration.current && previewScopeRef.current === scope) setFormError('Chưa thể phân tích với AI. Bạn vẫn có thể tự chọn loại, mức ưu tiên và gửi yêu cầu.');
                  } finally {
                    if (generation === previewGeneration.current) setPreviewBusy(false);
                  }
                }}>Phân tích với AI</Button>
                {!description.trim() && <p className="text-xs text-ink-muted">Nhập mô tả sự cố ở trên để bật phân tích AI.</p>}
                <p className="text-xs text-ink-secondary">Bạn kiểm tra rồi chọn áp dụng gợi ý. Chỉ nút Gửi yêu cầu mới gửi đến chủ trọ.</p>
                {preview && (
                  <div aria-live="polite" className="space-y-3 border-t border-primary/20 pt-3 text-sm">
                    {preview.classification ? <>
                      <h4 className="font-semibold text-ink">Gợi ý từ AI — bạn có thể chỉnh sửa</h4>
                      <dl className="grid gap-3 sm:grid-cols-2">
                        <div><dt className="text-xs text-ink-secondary">Loại sự cố đề xuất</dt><dd className="font-medium text-ink">{maintenanceCategoryMap[preview.classification.category]}</dd></div>
                        <div><dt className="text-xs text-ink-secondary">Mức ưu tiên đề xuất</dt><dd className="font-medium text-ink">{maintenancePriorityMap[preview.classification.priority].label}</dd></div>
                      </dl>
                      <div className="space-y-2"><h4 className="font-semibold">Tóm tắt của AI</h4><AiContent text={preview.classification.summary}/></div>
                      {preview.classification.missing_information.length > 0 && <div className="space-y-1">
                        <p className="font-medium">Thông tin cần bổ sung</p>
                        <AiList items={preview.classification.missing_information.slice(0, 5)}/>
                        <p className="text-xs text-ink-secondary">Bổ sung vào mô tả rồi bấm Phân tích với AI lần nữa, hoặc gửi với nội dung hiện tại.</p>
                      </div>}
                      <Button type="button" variant="outline" disabled={!roomReady || preview.original_description !== description || preview.room_id !== roomId} onClick={() => {
                        setCategory(preview.classification!.category);
                        setPriority(preview.classification!.priority);
                      }}>Áp dụng loại và mức ưu tiên đề xuất</Button>
                    </> : <p role="status">{preview.ai_classification_status === 'UNAVAILABLE'
                      ? 'Dịch vụ AI đang tạm thời không khả dụng. Bạn vẫn có thể tự chọn loại, mức ưu tiên và gửi yêu cầu.'
                      : 'Phản hồi AI chưa hợp lệ nên chưa được hiển thị. Bạn vẫn có thể tự chọn loại, mức ưu tiên và gửi yêu cầu.'}</p>}
                  </div>
                )}
              </section>
            )}
            <p className="text-sm text-ink-secondary">Sau khi gửi yêu cầu, bạn có thể thêm ảnh vào hồ sơ sự cố.</p>

            <div className="flex justify-end gap-3 pt-3">
              <Button type="button" variant="outline" onClick={() => setIsCreateOpen(false)}>Hủy</Button>
              <Button type="submit" disabled={!roomReady || !description.trim()} isLoading={submitMutation.isPending} leftIcon={<Send className="w-4 h-4" />}>Gửi yêu cầu</Button>
            </div>
          </form>
      </Dialog>

      {/* Request Details View Dialog */}
      {selectedDetail && (
        <Dialog
          isOpen={true}
          onClose={() => setSelectedDetail(null)}
          title="Chi tiết yêu cầu sửa chữa"
          maxWidth="2xl"
          className="md:max-w-4xl xl:max-w-5xl"
        >
          <div className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-3 pb-4 border-b border-border">
              <Badge variant={maintenanceStatusMap[selectedDetail.status].variant} size="md" dot>
                {maintenanceStatusMap[selectedDetail.status].label}
              </Badge>
              <span className="text-sm text-ink-secondary">
                Ngày báo: {formatDate(selectedDetail.created_at)}
              </span>
            </div>

            <div className="grid min-w-0 gap-6 py-2 lg:grid-cols-[minmax(0,1.15fr)_minmax(0,1fr)]">
            <section aria-label="Nội dung và hình ảnh" className="min-w-0 space-y-5">
              <div className="space-y-2">
              <h3 className="text-sm font-semibold">Nội dung báo hỏng</h3>
              <p className="whitespace-pre-wrap break-words text-base leading-relaxed text-ink">
                {selectedDetail.original_description}
              </p>
              </div>

            <ImageUploader targetType="MAINTENANCE" targetId={selectedDetail.id} files={detailMedia??uploadedFiles} onFileUploaded={()=>queryClient.invalidateQueries({queryKey:['media','MAINTENANCE',selectedDetail.id]})} onFileDeleted={()=>queryClient.invalidateQueries({queryKey:['media','MAINTENANCE',selectedDetail.id]})} maxFiles={4}/>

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
            </section>
            <section aria-label="Theo dõi sửa chữa" className="min-w-0 space-y-5 border-t border-border pt-5 lg:border-l lg:border-t-0 lg:pl-6 lg:pt-0">
              <MaintenanceWorkLogSection key={selectedDetail.id} maintenanceRequestId={selectedDetail.id} canAdd={false}/>
              <MaintenanceTimeline id={selectedDetail.id}/>
            </section>
            </div>

            <div className="flex flex-col gap-3 border-t border-border pt-4 sm:flex-row sm:items-center sm:justify-between">
              <Link className="text-link inline-flex min-h-11 items-center text-sm font-medium" to={`/cases/maintenance_request/${selectedDetail.id}`}>Mở hồ sơ để phản hồi kết quả và trao đổi</Link>
              <Button variant="outline" onClick={() => setSelectedDetail(null)}>
                Đóng
              </Button>
            </div>
          </div>
        </Dialog>
      )}
    </div>
  );
};
