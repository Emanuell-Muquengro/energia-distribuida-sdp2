// Interfaces TypeScript que espelham o JSON devolvido pelas APIs REST dos serviços Spring Boot.

export type Role = 'CONSUMER_NODE' | 'COORDINATOR' | 'CENTRAL';
export type DeviceType = 'CONSUMPTION' | 'PRODUCTION' | 'STORAGE';
export type DeviceStatus = 'ACTIVE' | 'INACTIVE' | 'UNAVAILABLE';

/** Resultado de POST /api/simulation/advance ("Avançar 1 hora"). */
export interface StepResult {
  fromHour: number;
  toHour: number;
  storedBeforeKwh: number;
  storedAfterKwh: number;
  movedKwh: number;
}

export interface PriorityDemand { priority: number; kwh: number; }

// ---------- Coordinator ----------
export interface LeaderView {
  instanceId: string; leader: boolean; leaderId: string | null;
  listening: boolean; otherCoordinators: string[];
}
export interface NetworkNode {
  id: string; name: string; role: Role; url: string | null; available: boolean; lastSeen: string;
  producedKwh: number; consumedKwh: number; storedKwh: number; storageCapacityKwh: number;
  surplusKwh: number; deficitKwh: number; unmetByPriority: PriorityDemand[];
}
export interface AllocationView {
  allocationId: string; providerId: string; consumerId: string; kwh: number; priority: number;
  status: 'PROPOSED' | 'CONFIRMED' | 'REJECTED'; reason: string | null;
}
export interface Demand { nodeId: string; priority: number; kwh: number; }
export interface RoundView {
  roundId: string; reason: string; startedAt: string; status: 'WAITING_CENTRAL' | 'COMPLETED';
  totalSurplusKwh: number; totalDeficitKwh: number;
  centralRequestedKwh: number; centralOfferedKwh: number | null;
  allocations: AllocationView[]; unmet: Demand[]; unmetKwh: number; note: string;
}

// ---------- Consumer Node ----------
export interface Device {
  id: number; name: string; type: DeviceType; status: DeviceStatus;
  powerKw: number | null; priority: number | null; startHour: number | null; endHour: number | null; dutyCycle: number | null;
  capacityKw: number | null; currentProductionKw: number | null;
  capacityKwh: number | null; storedKwh: number | null; minReserveKwh: number | null;
  maxChargeKw: number | null; maxDischargeKw: number | null;
}
export type DeviceRequest = Omit<Device, 'id'>;

export interface EnergyBalance {
  hour: number; intervalHours: number;
  productionCapacityKw: number; currentProductionKw: number; producedKwh: number;
  demandKw: number; consumedKwh: number; demandByPriority: PriorityDemand[];
  storageCapacityKwh: number; storedKwh: number; minReserveKwh: number; maxChargeKw: number; maxDischargeKw: number;
  netKwh: number; chargeKwh: number; dischargeKwh: number; surplusKwh: number; deficitKwh: number;
  unmetByPriority: PriorityDemand[]; status: 'SURPLUS' | 'DEFICIT' | 'BALANCED';
}
export interface AllocationProposed {
  allocationId: string; roundId: string; providerId: string; consumerId: string; kwh: number; priority: number;
}
export interface LedgerView {
  roundId: string | null; incoming: AllocationProposed[]; outgoing: AllocationProposed[];
  receivedKwh: number; sentKwh: number; compensations: string[];
}
export interface Simulation { hour: number; simulated: boolean; intervalHours: number; }
export interface NodeIdentity { id: string; role: Role; name: string; }

// ---------- Central ----------
export interface CentralSettings {
  capacityKw: number; currentProductionKw: number; storageCapacityKwh: number;
  storedKwh: number; minReserveKwh: number; supplyLimitKw: number;
}
export interface CentralView { settings: CentralSettings; availableKwh: number; }
