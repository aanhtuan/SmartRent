import { useEffect,useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { MediaFile } from '../../types';
import { mediaApi } from '../../api/mediaApi';
import { useAuth } from '../../context/AuthContext';
export function MediaImage({file,className}:{file:Pick<MediaFile,'id'|'file_name'>;className?:string}) {
 const {user}=useAuth();const [url,setUrl]=useState('');
 const query=useQuery({queryKey:['media-content',user?.id,file.id],queryFn:()=>mediaApi.download(file.id)});
 useEffect(()=>{if(!query.data)return;const value=URL.createObjectURL(query.data);setUrl(value);return()=>URL.revokeObjectURL(value);},[query.data]);
 if(query.isError)return <span className="block p-3 text-sm text-status-error">Không tải được ảnh. <button type="button" className="underline" onClick={()=>query.refetch()}>Thử lại</button></span>;
 if(!url)return <span role="status" className="block bg-surface-subtle p-3 text-sm text-ink-secondary">Đang tải ảnh…</span>;
 return <a href={url} target="_blank" rel="noreferrer" className="block"><img className={className} src={url} alt={file.file_name} loading="lazy"/></a>;
}
