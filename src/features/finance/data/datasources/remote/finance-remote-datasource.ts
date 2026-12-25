import { supabase } from '$infrastructure/data/supabase-client';
import type { ChargeDto, CustomerPaymentDto, EmployeeDto, OperationDto, ReservationDto, SummaryDto } from '../../dto/finance.dto';
export class FinanceRemoteDataSource {
  async load() { const [e,r,o,c,p] = await Promise.all([supabase.from('employees').select('id,full_name,role_title,email,phone,is_active,notes').order('full_name'),supabase.from('reservations').select('id,tracking_code,customer_name,service_category,preferred_date,status').neq('status','cancelled').order('created_at',{ascending:false}).limit(200),supabase.from('financial_operations').select('id,operation_type,amount,currency,occurred_at,category,description,status,employee_id,reservation_id').order('occurred_at',{ascending:false}).limit(100),supabase.from('financial_operations').select('id,amount,currency,occurred_at,description,reservation_id').eq('operation_type','customer_charge').eq('status','posted').order('occurred_at',{ascending:false}).limit(500),supabase.from('financial_operations').select('related_operation_id,amount,currency').eq('operation_type','customer_payment').eq('status','posted').limit(1000)]); if(e.error||r.error||o.error||c.error||p.error) throw new Error(e.error?.message||r.error?.message||o.error?.message||c.error?.message||p.error?.message||'Error de carga'); return { employees:(e.data??[]) as EmployeeDto[], reservations:(r.data??[]) as ReservationDto[], operations:(o.data??[]) as OperationDto[], charges:(c.data??[]) as ChargeDto[], customerPayments:(p.data??[]) as CustomerPaymentDto[] }; }
  async summary(from:string,to:string):Promise<SummaryDto[]>{
    const {data,error}=await supabase.rpc('get_financial_summary_by_currency',{
      p_from:from,
      p_to:to
    });
    if(error)throw error;
    return (data??[]) as SummaryDto[];
  }
  async rpc(name: Parameters<typeof supabase.rpc>[0], args: Record<string, unknown>) { const { error } = await supabase.rpc(name, args as never); if (error) throw error; }
  async createEmployee(input:{full_name:string;role_title:string;email:string|null;phone:string|null}){const {error}=await supabase.from('employees').insert(input);if(error)throw error;}
  async toggleEmployee(id:string,active:boolean){const {data,error}=await supabase.from('employees').update({is_active:active}).eq('id',id).select('id').maybeSingle();if(error)throw error;if(!data)throw new Error('No se actualizó ningún empleado. Verifica permisos y vuelve a cargar.');}
}
