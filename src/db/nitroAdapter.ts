import {open} from 'react-native-nitro-sqlite';
import {SqlDb, SqlValue} from './types';

let instance: Promise<SqlDb> | null = null;

/**
 * Opens the on-device database once. NOTE: transactions use BEGIN/COMMIT on the single
 * connection, so only run them while no other query is in flight (migrate() at startup).
 */
/** Opens the on-device database once. Foreign keys are enforced per-connection. */
export function getDb(): Promise<SqlDb> {
  if (!instance) {
    instance = (async () => {
      const conn = open({name: 'pocketpal.db'});
      conn.execute('PRAGMA foreign_keys = ON');
      conn.execute('PRAGMA journal_mode = WAL');
      const db: SqlDb = {
        async all<T>(sql: string, params: SqlValue[] = []) {
          const res = await conn.executeAsync(sql, params);
          return res.rows._array as unknown as T[];
        },
        async run(sql, params = []) {
          await conn.executeAsync(sql, params);
        },
        async transaction(fn) {
          await conn.executeAsync('BEGIN');
          try {
            await fn();
            await conn.executeAsync('COMMIT');
          } catch (e) {
            await conn.executeAsync('ROLLBACK');
            throw e;
          }
        },
      };
      return db;
    })();
  }
  return instance;
}
