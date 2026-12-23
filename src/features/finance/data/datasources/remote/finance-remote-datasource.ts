import { supabase } from '$infrastructure/data/supabase-client';
import type { ChargeDto, CustomerPaymentDto, EmployeeDto, OperationDto, ReservationDto, SummaryDto } from '../../dto/finance.dto';
export class FinanceRemoteDataSource {
  async load() { const [e,r,o,c,p] = await Promise.all([supabase.from('employees').select('id,full_name,role_title,email,phone,is_active,notes').order('full_name'),supabase.from('reservations').select('id,tracking_code,customer_name,service_category,preferred_date,status').neq('status','cancelled').order('created_at',{ascending:false}).limit(200),supabase.from('financial_operations').select('id,operation_type,amount,currency,occurred_at,category,description,status,employee_id,reservation_id').order('occurred_at',{ascending:false}).limit(100),supabase.from('financial_operations').select('id,amount,currency,occurred_at,description,reservation_id').eq('operation_type','customer_charge').eq('status','posted').order('occurred_at',{ascending:false}).limit(500),supabase.from('financial_operations').select('related_operation_id,amount,currency').eq('operation_type','customer_payment').eq('status','posted').limit(1000)]); if(e.error||r.error||o.error||c.error||p.error) throw new Error(e.error?.message||r.error?.message||o.error?.message||c.error?.message||p.error?.message||'Error de carga'); return { employees:(e.data??[]) as EmployeeDto[], reservations:(r.data??[]) as ReservationDto[], operations:(o.data??[]) as OperationDto[], charges:(c.data??[]) as ChargeDto[], customerPayments:(p.data??[]) as CustomerPaymentDto[] }; }
  async summary(from:string,to:string):Promise<SummaryDto[]>{
    type Row={id:string;operation_type:string;amount:number|string;currency:string;metadata:Record<string,unknown>|null;related_operation_id:string|null};
    const rows:Row[]=[];
    for(let offset=0;;offset+=1000){
      const {data,error}=await supabase.from('financial_operations')
        .select('id,operation_type,amount,currency,metadata,related_operation_id')
        .eq('status','posted').gte('occurred_at',from).lte('occurred_at',to)
        .order('occurred_at',{ascending:true}).range(offset,offset+999);
      if(error)throw error;
      const page=(data??[]) as Row[];
      rows.push(...page);
      if(page.length<1000)break;
    }
    const chargeRows=rows.filter(row=>row.operation_type==='customer_charge');
    const chargeIds=chargeRows.map(row=>row.id);
    const paidByCharge=new Map<string,number>();
    for(let offset=0;offset<chargeIds.length;offset+=100){
      const ids=chargeIds.slice(offset,offset+100);
      const {data,error}=await supabase.from('financial_operations')
        .select('related_operation_id,amount').eq('operation_type','customer_payment')
        .eq('status','posted').in('related_operation_id',ids);
      if(error)throw error;
      for(const payment of data??[]){
        const id=payment.related_operation_id as string|null;
        if(id)paidByCharge.set(id,(paidByCharge.get(id)??0)+Number(payment.amount));
      }
    }
    const grouped=new Map<string,SummaryDto>();
    const get=(currency:string)=>{let value=grouped.get(currency);if(!value){value={currency,sales_gross:0,managed_sales_commission:0,customer_cash_in:0,customer_refunds:0,operating_expenses:0,inventory_purchases:0,labor_accrued:0,employee_cash_out:0,estimated_cash_flow:0,unpaid_customer_charges:0};grouped.set(currency,value)}return value};
    for(const row of rows){
      const value=get(row.currency||'USD'),amount=Number(row.amount);
      switch(row.operation_type){
        case 'customer_charge': if(row.metadata?.fulfillment_model!=='managed_sale')value.sales_gross+=amount; break;
        case 'managed_sale_commission': value.managed_sales_commission+=amount; break;
        case 'customer_payment': value.customer_cash_in+=amount; value.estimated_cash_flow+=amount; break;
        case 'customer_refund': value.customer_refunds+=amount; value.estimated_cash_flow-=amount; break;
        case 'operating_expense': value.operating_expenses+=amount; value.estimated_cash_flow-=amount; break;
        case 'purchase': value.inventory_purchases+=amount; break;
        case 'labor_accrual': value.labor_accrued+=amount; break;
        case 'employee_payment': value.employee_cash_out+=amount; value.estimated_cash_flow-=amount; break;
        case 'capital_contribution': value.estimated_cash_flow+=amount; break;
        case 'owner_withdrawal': value.estimated_cash_flow-=amount; break;
      }
    }
    for(const charge of chargeRows){
      const value=get(charge.currency||'USD');
      value.unpaid_customer_charges+=Math.max(0,Number(charge.amount)- (paidByCharge.get(charge.id)??0));
    }
    return [...grouped.values()].sort((a,b)=>a.currency.localeCompare(b.currency));
  }
  async rpc(name: Parameters<typeof supabase.rpc>[0], args: Record<string, unknown>) { const { error } = await supabase.rpc(name, args as never); if (error) throw error; }
  async createEmployee(input:{full_name:string;role_title:string;email:string|null;phone:string|null}){const {error}=await supabase.from('employees').insert(input);if(error)throw error;}
  async toggleEmployee(id:string,active:boolean){const {data,error}=await supabase.from('employees').update({is_active:active}).eq('id',id).select('id').maybeSingle();if(error)throw error;if(!data)throw new Error('No se actualizó ningún empleado. Verifica permisos y vuelve a cargar.');}
}
