import React, { useEffect, useRef } from 'react';
import { NavLink } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { LayoutDashboard, Building2, DoorOpen, Users, FileText, CreditCard, Wrench, Bell, LogOut, X, Home, Zap } from 'lucide-react';
import { cn } from '../../utils/cn';
interface SidebarProps { isOpen: boolean; onClose: () => void; }
export const Sidebar: React.FC<SidebarProps> = ({isOpen,onClose}) => {
  const {user,logout}=useAuth();
  const owner=user?.role==='LANDLORD';
  const technician=user?.role==='TECHNICIAN';
  const sidebar=useRef<HTMLElement>(null);
  const close=useRef(onClose);close.current=onClose;
  useEffect(()=>{
    if(!isOpen) return;
    const previous=document.activeElement as HTMLElement|null;
    sidebar.current?.querySelector<HTMLButtonElement>('[aria-label="Đóng menu"]')?.focus();
    const handler=(e:KeyboardEvent)=>{
      if(e.key==='Escape') close.current();
      if(e.key==='Tab') {
        const nodes=Array.from(sidebar.current?.querySelectorAll<HTMLElement>('a[href],button')??[]);
        if(e.shiftKey && document.activeElement===nodes[0]) {e.preventDefault();nodes.at(-1)?.focus();}
        else if(!e.shiftKey && document.activeElement===nodes.at(-1)) {e.preventDefault();nodes[0]?.focus();}
      }
    };
    document.addEventListener('keydown',handler);
    return ()=>{document.removeEventListener('keydown',handler);previous?.focus();};
  },[isOpen]);
  const items=owner ? [
    {to:'/landlord/dashboard',label:'Tổng quan',icon:LayoutDashboard},
    {to:'/landlord/rooms',label:'Phòng trọ',icon:DoorOpen},
    {to:'/landlord/properties',label:'Nhà trọ',icon:Building2},
    {to:'/landlord/tenants',label:'Khách thuê',icon:Users},
    {to:'/landlord/contracts',label:'Hợp đồng',icon:FileText},
    {to:'/landlord/utilities',label:'Điện nước',icon:Zap},
    {to:'/invoices',label:'Hóa đơn & Công nợ',icon:CreditCard},
    {to:'/landlord/maintenance',label:'Yêu cầu sửa chữa',icon:Wrench},
    {to:'/landlord/technicians',label:'Thợ sửa chữa',icon:Users},
    {to:'/notifications',label:'Thông báo',icon:Bell},
  ] : technician ? [
    {to:'/technician/jobs',label:'Việc của tôi',icon:Wrench},
    {to:'/notifications',label:'Thông báo',icon:Bell},
  ] : [
    {to:'/tenant/dashboard',label:'Tổng quan thuê trọ',icon:Home},
    {to:'/tenant/contracts',label:'Hợp đồng của tôi',icon:FileText},
    {to:'/invoices',label:'Hóa đơn từng khoản',icon:CreditCard},
    {to:'/tenant/utility-insights',label:'Thống kê điện nước',icon:Zap},
    {to:'/tenant/maintenance',label:'Hồ sơ sửa chữa',icon:Wrench},
    {to:'/notifications',label:'Thông báo',icon:Bell},
  ];
  return <>
    {isOpen && <div className="fixed inset-0 z-40 bg-ink/40 lg:hidden" onClick={onClose} aria-hidden="true" />}
    <aside ref={sidebar} aria-label="Điều hướng SmartRent" className={cn('fixed inset-y-0 left-0 z-50 flex w-64 shrink-0 flex-col border-r border-border bg-surface transition-transform duration-200 lg:static lg:translate-x-0',isOpen?'translate-x-0':'-translate-x-full')}>
      <div className="flex h-20 items-center justify-between px-6 border-b border-border">
        <div className="flex items-center gap-3"><Building2 className="h-7 w-7 text-primary" strokeWidth={1.6}/><div><span className="font-display text-xl font-normal tracking-normal text-primary">SmartRent</span><p className="text-sm text-ink-secondary">{owner?'Quản lý nội bộ':technician?'Công việc sửa chữa':'Không gian người thuê'}</p></div></div>
        <button type="button" onClick={onClose} className="flex h-11 w-11 items-center justify-center rounded-control hover:bg-surface-subtle lg:hidden" aria-label="Đóng menu"><X className="h-5 w-5"/></button>
      </div>
      <nav aria-label="Menu chính" className="flex-1 space-y-1 overflow-y-auto px-3 py-5">{items.map(({to,label,icon:Icon})=><NavLink key={to} to={to} onClick={onClose} className={({isActive})=>cn('flex min-h-11 items-center gap-3 rounded-control px-3 py-2.5 text-sm transition-colors',isActive?'bg-primary-soft text-primary-dark font-semibold':'text-ink-secondary hover:bg-surface-subtle hover:text-ink')}><Icon className="h-[18px] w-[18px] shrink-0" strokeWidth={1.7}/><span>{label}</span></NavLink>)}</nav>
      <div className="border-t border-border px-5 py-5"><p className="text-sm font-medium">{owner?'Tài khoản chủ trọ':technician?'Tài khoản thợ':'Tài khoản người thuê'}</p><p className="mt-1 truncate text-sm text-ink-secondary" title={user?.email}>{user?.email}</p><button type="button" onClick={logout} className="mt-3 inline-flex min-h-11 items-center gap-2 rounded-control text-sm text-ink-secondary hover:text-status-error" aria-label="Đăng xuất"><LogOut className="h-4 w-4"/>Đăng xuất</button></div>
    </aside>
  </>;
};
