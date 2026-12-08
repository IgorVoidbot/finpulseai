import { api } from './client';
import type {
  Account, Bill, BillRequest, ContributionItemRequest, CreateAccount, ImportResult, Page, PlanResponse, Profile, ProjectionResult,
  SafeBalanceBreakdown, TokenResponse, Transaction, TransactionCategory, UpdateProfile,
} from './types';

export const authApi = {
  login: (email: string, password: string) =>
    api<TokenResponse>('/auth/login', { method: 'POST', body: { email, password }, auth: false }),
  register: (email: string, password: string) =>
    api<TokenResponse>('/auth/register', { method: 'POST', body: { email, password }, auth: false }),
};

export const profileApi = {
  get: () => api<Profile>('/profile'),
  update: (body: UpdateProfile) => api<Profile>('/profile', { method: 'PUT', body }),
};

export const accountsApi = {
  list: () => api<Account[]>('/accounts'),
  create: (body: CreateAccount) => api<Account>('/accounts', { method: 'POST', body }),
  /** Só metadados: nome e ciclo do cartão. Nunca mexe no saldo. Campo omitido fica como está no servidor. */
  update: (id: string, body: { name?: string; closingDay?: number; dueDay?: number }) =>
    api<Account>(`/accounts/${id}`, { method: 'PUT', body }),
  /** Confirma o saldo real agora. Com versão desatualizada (a conta mudou depois da leitura), responde 409. */
  confirmBalance: (id: string, body: { balance: string; expectedVersion: number }) =>
    api<Account>(`/accounts/${id}/balance`, { method: 'PUT', body }),
};

export const cashflowApi = {
  safeBalance: () => api<SafeBalanceBreakdown>('/cashflow/safe-balance'),
};

export const planApi = {
  today: () => api<PlanResponse>('/plan/today'),
  simulation: (monthlyContribution: string, signal?: AbortSignal) =>
    api<ProjectionResult>(`/plan/simulation?monthlyContribution=${encodeURIComponent(monthlyContribution)}`, { signal }),
  confirm: (items: ContributionItemRequest[]) =>
    api<{ id: string; totalAmount: string }>('/contributions', { method: 'POST', body: { items } }),
};

export const transactionsApi = {
  list: (params: { page?: number; size?: number; category?: TransactionCategory; accountId?: string }) => {
    const q = new URLSearchParams();
    Object.entries(params).forEach(([k, v]) => v !== undefined && q.set(k, String(v)));
    return api<Page<Transaction>>(`/transactions?${q.toString()}`);
  },
  create: (body: { accountId: string; occurredOn: string; amount: string; direction: 'EXPENSE' | 'INCOME';
    description: string; category?: TransactionCategory }) =>
    api<Transaction>('/transactions', { method: 'POST', body }),
  updateCategory: (id: string, category: TransactionCategory, learnRule: boolean) =>
    api<{ transaction: Transaction; learnedKeyword: string | null; reappliedCount: number }>(
      `/transactions/${id}/category`, { method: 'PATCH', body: { category, learnRule } }),
  import: (accountId: string, file: File) => {
    const form = new FormData();
    form.append('file', file);
    return api<ImportResult>(`/imports?accountId=${encodeURIComponent(accountId)}`, { method: 'POST', form });
  },
};

export const billsApi = {
  list: () => api<Bill[]>('/bills'),
  create: (body: BillRequest) => api<Bill>('/bills', { method: 'POST', body }),
  update: (id: string, body: BillRequest) => api<Bill>(`/bills/${id}`, { method: 'PUT', body }),
  remove: (id: string) => api<void>(`/bills/${id}`, { method: 'DELETE' }),
};

export const meApi = {
  /** LGPD: exclui a conta e todos os dados financeiros. 204 sem corpo; o token deixa de valer na hora. */
  remove: () => api<void>('/me', { method: 'DELETE' }),
};
