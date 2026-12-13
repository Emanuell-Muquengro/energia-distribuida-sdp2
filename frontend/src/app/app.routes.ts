import { Routes } from '@angular/router';
import { Dashboard } from './pages/dashboard/dashboard';
import { NodePage } from './pages/node/node-page';
import { CentralPage } from './pages/central/central-page';

export const routes: Routes = [
  { path: '', component: Dashboard, title: 'Dashboard · Energia Distribuída' },
  { path: 'nodes/:id', component: NodePage, title: 'Consumer Node · Energia Distribuída' },
  { path: 'central', component: CentralPage, title: 'Central · Energia Distribuída' },
  { path: '**', redirectTo: '' },
];
