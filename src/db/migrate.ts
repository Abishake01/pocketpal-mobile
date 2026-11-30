import {Migration, migrations} from './migrations';
import {SqlDb} from './types';

/** Applies pending migrations in order, each atomically. Version tracked via PRAGMA user_version. */
export async function migrate(db: SqlDb, list: Migration[] = migrations): Promise<number> {
  const [row] = await db.all<{user_version: number}>('PRAGMA user_version');
  let current = Number(row?.user_version ?? 0);
  const latest = list[list.length - 1]?.version ?? 0;
  if (current > latest) {
    throw new Error(`Database version ${current} is newer than app supports (${latest}). Update the app.`);
  }
  for (const m of list.filter(x => x.version > current).sort((a, b) => a.version - b.version)) {
    await db.transaction(async () => {
      for (const s of m.statements) {
        await db.run(s);
      }
      // PRAGMA can't be parameterised; version is a trusted integer literal.
      await db.run(`PRAGMA user_version = ${Number(m.version)}`);
    });
    current = m.version;
  }
  return current;
}
