import { apiClient } from './client';
import { Invoice,InvoiceSummary } from '../types/invoice';
import { PageResponse } from '../types';
export interface InvoicePaymentQr {
 qr: { id:string; file_name:string; created_at:string } | null;
 status: 'NONE' | 'READY' | 'MANUAL' | 'NOT_PAYABLE';
 transfer_qr: { image_data_url:string; amount:number; reference:string; invoice_revision:number } | null;
}
const post=(path:string,body:unknown)=>apiClient<Invoice>(path,{method:'POST',body:JSON.stringify(body)});
export const invoiceApi={
 paymentQr:(id:string)=>apiClient<InvoicePaymentQr>(`/api/invoices/${id}/payment-qr`),
 uploadPaymentQr:(id:string,file:File)=>{const body=new FormData();body.append('file',file);return apiClient<InvoicePaymentQr>(`/api/invoices/${id}/payment-qr`,{method:'POST',body});},
 get:(id:string)=>apiClient<Invoice>(`/api/invoices/${id}`),
 list:(page=1,size=20,filters:{period?:string;state?:string;category?:string}={})=>apiClient<PageResponse<Invoice>>('/api/invoices',{params:{page,page_size:size,...filters}}),
 report:(month:string)=>apiClient<InvoiceSummary>('/api/invoices/report',{params:{month:month+'-01'}}),
 fromReading:(data:{contract_id:string;billing_period:string;due_date:string;adjustment_reason?:string|null})=>post('/api/invoices/from-meter-reading',data),
 create:(data:unknown)=>post('/api/invoices',data),
 issue:(invoice:Invoice)=>post(`/api/invoices/${invoice.id}/issue`,{revision:invoice.revision}),
 receive:(id:string,data:unknown)=>post(`/api/invoices/${id}/receipts`,data),
 proof:(id:string,data:unknown)=>post(`/api/invoices/${id}/proofs`,data),
 review:(id:string,proof:string,data:unknown)=>post(`/api/invoices/${id}/proofs/${proof}/review`,data),
 reverse:(invoice:Invoice,receipt:string,reason:string)=>post(`/api/invoices/${invoice.id}/receipts/${receipt}/reverse`,{revision:invoice.revision,reason}),
};
