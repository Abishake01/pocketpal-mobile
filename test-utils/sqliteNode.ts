import type {SqlDb, SqlValue} from '../src/db/types';

/** Real SQLite (Node's built-in node:sqlite) behind the app's SqlDb interface. */
export function createNodeDb(): SqlDb {
  // eslint-disable-next-line @typescript-eslint/no-require-imports
  const {DatabaseSync} = (globalThis as any).process.getBuiltinModule('node:sqlite');
  const d = new DatabaseSync(':memory:');
  d.exec('PRAGMA foreign_keys = ON');
  return {
    async all(sql: string, params: SqlValue[] = []) {
      return d.prepare(sql).all(...params);
    },
    async run(sql: string, params: SqlValue[] = []) {
      d.prepare(sql).run(...params);
    },
    async transaction(fn) {
      d.exec('BEGIN');
      try {
        await fn();
        d.exec('COMMIT');
      } catch (e) {
        d.exec('ROLLBACK');
        throw e;
      }
    },
  } as SqlDb;
}
