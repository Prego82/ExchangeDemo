export type AssetClass = 'STOCK' | 'ETF' | 'CRYPTO' | 'FX';
export type Side = 'BUY' | 'SELL';

export interface Instrument {
  symbol: string;
  name: string;
  assetClass: AssetClass;
  currency: string;
  feedSymbol: string;
  seedPrice: number;
  annualVol: number;
}

export interface Quote {
  symbol: string;
  name: string;
  assetClass: AssetClass;
  last: number;
  bid: number;
  ask: number;
  reference: number;
  high: number;
  low: number;
  change: number;
  changePct: number;
  source: string;
  updatedAt: string;
}

export interface Candle {
  time: number;
  open: number;
  high: number;
  low: number;
  close: number;
}

export interface FeedHealth {
  feed: string;
  healthy: boolean;
  consecutiveFailures: number;
  lastSuccess: string | null;
  lastError: string | null;
}

export interface MarketStatus {
  mode: string;
  candleSeconds: number;
  feeds: FeedHealth[];
}

export interface AccountSummary {
  id: number;
  name: string;
  currency: string;
  cash: number;
  initialCash: number;
  createdAt: string;
}

export interface PositionView {
  symbol: string;
  name: string;
  assetClass: AssetClass;
  quantity: number;
  averagePrice: number;
  lastPrice: number;
  costBasis: number;
  marketValue: number;
  unrealizedPnl: number;
  unrealizedPnlPct: number;
  ownerAgentId: number | null;
  openedAt: string;
}

export interface PortfolioView {
  accountId: number;
  name: string;
  currency: string;
  cash: number;
  positionsValue: number;
  equity: number;
  initialCash: number;
  realizedPnl: number;
  unrealizedPnl: number;
  totalPnl: number;
  totalPnlPct: number;
  fees: number;
  positions: PositionView[];
  valuedAt: string;
}

export interface TradeView {
  id: number;
  accountId: number;
  symbol: string;
  side: Side;
  quantity: number;
  price: number;
  notional: number;
  fee: number;
  realizedPnl: number | null;
  agentId: number | null;
  agentName: string | null;
  reason: string | null;
  executedAt: string;
}

export interface OrderPayload {
  symbol: string;
  side: Side;
  quantity?: number | null;
  notional?: number | null;
}

export type StrategyType = 'SMA_CROSSOVER' | 'RSI_REVERSION' | 'DONCHIAN_BREAKOUT' | 'MACD_MOMENTUM';

export interface StrategyInfo {
  type: StrategyType;
  name: string;
  description: string;
  defaultParams: Record<string, number>;
}

export type AgentStatus = 'RUNNING' | 'STOPPED';

export interface AgentStats {
  trades: number;
  closedTrades: number;
  winningTrades: number;
  winRatePct: number;
  realizedPnl: number;
  unrealizedPnl: number;
  openPositions: number;
}

export interface AgentView {
  id: number;
  name: string;
  strategy: StrategyType;
  strategyName: string;
  accountId: number;
  symbols: string[];
  params: Record<string, number>;
  allocationPct: number;
  stopLossPct: number;
  takeProfitPct: number;
  trailingStopPct: number;
  maxOpenPositions: number;
  cooldownSeconds: number;
  status: AgentStatus;
  createdAt: string;
  stats: AgentStats;
}

export interface AgentRequest {
  name: string;
  strategy: StrategyType;
  accountId: number | null;
  symbols: string[];
  params: Record<string, number>;
  allocationPct: number;
  stopLossPct: number;
  takeProfitPct: number;
  trailingStopPct: number;
  maxOpenPositions: number;
  cooldownSeconds: number;
}

export type DecisionType =
  | 'BUY' | 'SELL' | 'STOP_LOSS' | 'TAKE_PROFIT' | 'TRAILING_STOP'
  | 'REJECTED' | 'ERROR' | 'STARTED' | 'STOPPED';

export interface AgentDecision {
  sequence: number;
  agentId: number;
  agentName: string;
  symbol: string | null;
  type: DecisionType;
  reason: string;
  price: number | null;
  tradeId: number | null;
  time: string;
}

export interface SymbolMonitor {
  symbol: string;
  signal: string;
  reason: string;
  indicators: Record<string, number>;
  price: number;
  inPosition: boolean;
  bars: number;
  requiredBars: number;
  evaluatedAt: string;
}

export const ASSET_CLASSES: { key: AssetClass; label: string }[] = [
  { key: 'STOCK', label: 'Stocks' },
  { key: 'ETF', label: 'ETFs' },
  { key: 'CRYPTO', label: 'Crypto' },
  { key: 'FX', label: 'FIAT / FX' },
];
