import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  AccountSummary, AgentDecision, AgentRequest, AgentView, Candle, Instrument, MarketStatus,
  OrderPayload, PortfolioView, Quote, StrategyInfo, SymbolMonitor, TradeView,
} from './models';

/** Thin typed wrapper over the backend REST API. */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api';

  // ---- market
  instruments(): Observable<Instrument[]> {
    return this.http.get<Instrument[]>(`${this.base}/market/instruments`);
  }
  quotes(): Observable<Quote[]> {
    return this.http.get<Quote[]>(`${this.base}/market/quotes`);
  }
  candles(symbol: string): Observable<Candle[]> {
    return this.http.get<Candle[]>(`${this.base}/market/candles/${encodeURIComponent(symbol)}`);
  }
  marketStatus(): Observable<MarketStatus> {
    return this.http.get<MarketStatus>(`${this.base}/market/status`);
  }

  // ---- account
  accounts(): Observable<AccountSummary[]> {
    return this.http.get<AccountSummary[]>(`${this.base}/accounts`);
  }
  portfolio(accountId: number): Observable<PortfolioView> {
    return this.http.get<PortfolioView>(`${this.base}/accounts/${accountId}/portfolio`);
  }
  trades(accountId: number, limit = 100): Observable<TradeView[]> {
    return this.http.get<TradeView[]>(`${this.base}/accounts/${accountId}/trades`, { params: { limit } });
  }
  placeOrder(accountId: number, order: OrderPayload): Observable<TradeView> {
    return this.http.post<TradeView>(`${this.base}/accounts/${accountId}/orders`, order);
  }
  resetAccount(accountId: number): Observable<void> {
    return this.http.post<void>(`${this.base}/accounts/${accountId}/reset`, {});
  }

  // ---- agents
  agents(): Observable<AgentView[]> {
    return this.http.get<AgentView[]>(`${this.base}/agents`);
  }
  strategies(): Observable<StrategyInfo[]> {
    return this.http.get<StrategyInfo[]>(`${this.base}/agents/strategies`);
  }
  createAgent(req: AgentRequest): Observable<AgentView> {
    return this.http.post<AgentView>(`${this.base}/agents`, req);
  }
  updateAgent(id: number, req: AgentRequest): Observable<AgentView> {
    return this.http.put<AgentView>(`${this.base}/agents/${id}`, req);
  }
  deleteAgent(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/agents/${id}`);
  }
  startAgent(id: number): Observable<AgentView> {
    return this.http.post<AgentView>(`${this.base}/agents/${id}/start`, {});
  }
  stopAgent(id: number): Observable<AgentView> {
    return this.http.post<AgentView>(`${this.base}/agents/${id}/stop`, {});
  }
  agentDecisions(id: number, limit = 100): Observable<AgentDecision[]> {
    return this.http.get<AgentDecision[]>(`${this.base}/agents/${id}/decisions`, { params: { limit } });
  }
  allDecisions(limit = 100): Observable<AgentDecision[]> {
    return this.http.get<AgentDecision[]>(`${this.base}/agents/decisions`, { params: { limit } });
  }
  agentMonitor(id: number): Observable<SymbolMonitor[]> {
    return this.http.get<SymbolMonitor[]>(`${this.base}/agents/${id}/monitor`);
  }
}

/** Extracts the human-readable message from a backend ProblemDetail or a network error. */
export function errorMessage(err: unknown): string {
  if (err instanceof HttpErrorResponse) {
    const body = err.error as { detail?: string; title?: string } | null;
    if (body && typeof body === 'object' && (body.detail || body.title)) {
      return body.detail ?? body.title ?? err.message;
    }
    return err.status === 0 ? 'Backend not reachable' : err.message;
  }
  return String(err);
}
