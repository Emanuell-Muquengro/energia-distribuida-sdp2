/**
 * Endereços dos serviços, vistos a partir do BROWSER.
 * Podem existir vários Coordinators (failover): o frontend pergunta a cada um quem é o líder
 * e passa a usar esse — se o líder cair, muda sozinho para o novo líder.
 * Os Consumer Nodes NÃO estão aqui: são descobertos dinamicamente através do Coordinator.
 */
export const CONFIG = {
  coordinators: ['http://localhost:8080', 'http://localhost:8079'],
  central: 'http://localhost:8090',
  launcher: 'http://localhost:8070',   // EXPERIMENTAL: só usado se o Launcher estiver a correr
  refreshMs: 2000,
};
