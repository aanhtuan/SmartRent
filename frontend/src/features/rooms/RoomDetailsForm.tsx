import { useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../shared/api/client';
import { Room } from '../../shared/types';
import { Button, Dialog, Input, Select } from '../../shared/components/ui';
export function RoomDetailsForm({ room, onClose }: {room: Room; onClose: () => void}) {
  const [rent,setRent]=useState(room.monthly_rent==null?'':String(room.monthly_rent));
  const [capacity,setCapacity]=useState(room.max_occupants==null?'':String(room.max_occupants));
  const [status,setStatus]=useState(room.status);
  const [area,setArea]=useState(room.area_m2==null?'':String(room.area_m2));
  const [description,setDescription]=useState(room.description||'');
  const query=useQueryClient();
  const save=useMutation({mutationFn:async()=>{if(status!==room.status)await apiClient(`/api/rooms/${room.id}`,{method:'PATCH',body:JSON.stringify({status})});return apiClient<Room>(`/api/rooms/${room.id}/details`,{method:'PATCH',body:JSON.stringify({max_occupants:capacity===''?null:Number(capacity),monthly_rent:rent===''?null:Number(rent),area_m2:area===''?null:Number(area),description,source_url:room.source_url??null,image_urls:room.image_urls??[]})});},onSuccess:()=>{query.invalidateQueries({queryKey:['rooms']});query.invalidateQueries({queryKey:['rental-operations']});onClose();}});
  return <Dialog isOpen={true} onClose={onClose} title={`Thông tin phòng ${room.room_code}`}><form className="space-y-4" onSubmit={e=>{e.preventDefault();save.mutate();}}>
    {!!room.image_urls?.length && <div className="grid grid-cols-2 gap-2">{room.image_urls.map((url,i)=><img key={url} src={url} alt={`Ảnh phòng ${room.room_code} ${i+1}`} className="h-36 w-full object-cover rounded-control" loading="lazy" />)}</div>}
    <Input label="Giá thuê / tháng (VNĐ)" type="number" min="0" step="1" max="1000000000000" value={rent} onChange={e=>setRent(e.target.value)} />
    <Input label="Số người tối đa" type="number" min={1} step={1} value={capacity} onChange={e=>setCapacity(e.target.value)} helperText="Bao gồm người đại diện và những người ở cùng."/>
    {room.status!=='OCCUPIED' && <Select label="Trạng thái phòng" value={status} onChange={e=>setStatus(e.target.value as Room['status'])} options={[{value:'AVAILABLE',label:'Trống'},{value:'MAINTENANCE',label:'Bảo trì'},{value:'INACTIVE',label:'Ngừng sử dụng'}]}/>}
    <Input label="Diện tích (m²)" type="number" min="0.01" step="0.01" value={area} onChange={e=>setArea(e.target.value)} />
    <label className="block text-sm">Mô tả<textarea className="mt-2 w-full border border-border rounded-control p-2" maxLength={4000} value={description} onChange={e=>setDescription(e.target.value)} /></label>
    <p className="text-xs text-ink-secondary">Để trống khi chưa xác minh diện tích. Thay đổi giá phòng không đổi giá đã thỏa thuận trong hợp đồng.</p>
    {save.isError && <p role="alert" className="text-status-error text-sm">Không lưu được thông tin phòng. Kiểm tra dữ liệu và thử lại.</p>}
    <Button type="submit" isLoading={save.isPending}>Lưu thông tin</Button>
  </form></Dialog>;
}
