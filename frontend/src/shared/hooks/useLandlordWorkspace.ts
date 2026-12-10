import { useQuery } from '@tanstack/react-query';
import { propertyApi, roomApi, tenantApi, contractApi } from '../api';
import { PageResponse } from '../types';
import { useAuth } from '../context/AuthContext';
export async function collectPages<T>(fetch: (page: number) => Promise<PageResponse<T>>, pageSize = 100): Promise<T[]> {
  const items:T[]=[];
  for(let page=1;page<=100;page++) { const batch=await fetch(page);items.push(...batch.items);if(batch.items.length<pageSize) return items; }
  throw new Error('Danh sách quá lớn để tải một lần. Vui lòng giới hạn khu trọ.');
}
export function useLandlordWorkspace(enabled=true) {
  const {user}=useAuth(); const active=enabled && user?.role==='LANDLORD';
  const properties=useQuery({queryKey:['properties','workspace',user?.id],queryFn:()=>collectPages(page=>propertyApi.list({page,page_size:100})),enabled:active});
  const rooms=useQuery({queryKey:['rooms','workspace',user?.id,properties.data?.map(p=>p.id)],queryFn:async()=> (await Promise.all((properties.data??[]).map(p=>collectPages(page=>roomApi.listByProperty(p.id,{page,page_size:100}))))).flat(),enabled:active && !!properties.data});
  const contracts=useQuery({queryKey:['contracts','workspace',user?.id],queryFn:()=>collectPages(page=>contractApi.list({page,page_size:100})),enabled:active});
  const tenants=useQuery({queryKey:['tenants','workspace',user?.id],queryFn:()=>collectPages(page=>tenantApi.list({page,page_size:100})),enabled:active});
  return {properties:properties.data??[],rooms:rooms.data??[],contracts:contracts.data??[],tenants:tenants.data??[],isLoading:active && (properties.isPending||rooms.isPending||contracts.isPending||tenants.isPending),error:properties.error||rooms.error||contracts.error||tenants.error,refetch:()=>Promise.all([properties.refetch(),rooms.refetch(),contracts.refetch(),tenants.refetch()])};
}
