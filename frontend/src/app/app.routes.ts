import { Routes } from '@angular/router';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'market' },
  { path: 'market', title: 'Market · ExchangeDemo', loadComponent: () => import('./pages/market.page').then(m => m.MarketPage) },
  { path: 'portfolio', title: 'Demo account · ExchangeDemo', loadComponent: () => import('./pages/portfolio.page').then(m => m.PortfolioPage) },
  { path: 'agents', title: 'Agents · ExchangeDemo', loadComponent: () => import('./pages/agents.page').then(m => m.AgentsPage) },
  { path: '**', redirectTo: 'market' },
];
