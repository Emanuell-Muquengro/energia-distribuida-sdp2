import { HttpErrorResponse } from '@angular/common/http';

/** Extrai a mensagem de erro devolvida pelo backend (ApiError / GlobalExceptionHandler). */
export function errorMessage(err: unknown): string {
  if (err instanceof HttpErrorResponse) {
    if (err.status === 0) return 'Serviço inacessível (está a correr? CORS?)';
    return err.error?.message ?? `Erro ${err.status}`;
  }
  return err instanceof Error ? err.message : String(err);
}
