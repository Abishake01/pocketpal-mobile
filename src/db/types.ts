/** Minimal async SQL surface so the migration/repo layer is driver-agnostic (and testable). */
export type SqlValue = string | number | null;

export interface SqlDb {
  all<T = Record<string, SqlValue>>(sql: string, params?: SqlValue[]): Promise<T[]>;
  run(sql: string, params?: SqlValue[]): Promise<void>;
  /** Run statements atomically; rolls back if fn throws. */
  transaction(fn: () => Promise<void>): Promise<void>;
}
