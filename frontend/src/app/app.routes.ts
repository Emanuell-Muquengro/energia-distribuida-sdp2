import { Routes } from '@angular/router';
import { Dashboard } from './pages/dashboard/dashboard';
import { NodePage } from './pages/node/node-page';
import { CentralPage } from './pages/central/central-page';
import { CoordinatorsPage } from './pages/coordinators/coordinators-page';

export const routes: Routes = [
  { path: '', component: Dashboard, title: 'Visão geral - Energia Distribuída' },
  { path: 'nodes/:id', component: NodePage, title: 'Consumer Node - Energia Distribuída' },
  { path: 'coordinators', component: CoordinatorsPage, title: 'Coordinators - Energia Distribuída' },
  { path: 'central', component: CentralPage, title: 'Central - Energia Distribuída' },
  { path: '**', redirectTo: '' },
];
