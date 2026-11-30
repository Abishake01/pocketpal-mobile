import {migrate} from '../src/db/migrate';
import {LATEST_VERSION, migrations} from '../src/db/migrations';
import {createNodeDb} from '../test-utils/sqliteNode';

describe('database migrations', () => {
  it('creates every required table and seeds 8 characters + preferences', async () => {
    const db = createNodeDb();
    expect(await migrate(db)).toBe(LATEST_VERSION);
    const tables = (await db.all<{name: string}>(`SELECT name FROM sqlite_master WHERE type='table'`)).map(t => t.name);
    for (const t of ['characters','user_preferences','reminders','reminder_history','screen_usage_sessions','daily_usage_summary','water_intake','focus_sessions','excluded_applications']) {
      expect(tables).toContain(t);
    }
    expect((await db.all(`SELECT id FROM characters`)).length).toBe(8);
    const [prefs] = await db.all<any>(`SELECT * FROM user_preferences`);
    expect(prefs.active_character_id).toBe('cat');
    expect(prefs.display_mode).toBe('bubble');
  });

  it('is idempotent', async () => {
    const db = createNodeDb();
    await migrate(db);
    await migrate(db);
    expect((await db.all(`SELECT id FROM characters`)).length).toBe(8);
  });

  it('rolls back a failing migration and keeps the previous version', async () => {
    const db = createNodeDb();
    await migrate(db);
    const bad = [...migrations, {version: LATEST_VERSION + 1, name: 'bad', statements: ['CREATE TABLE t1 (a)', 'THIS IS NOT SQL']}];
    await expect(migrate(db, bad)).rejects.toThrow();
    const [{user_version}] = await db.all<any>('PRAGMA user_version');
    expect(user_version).toBe(LATEST_VERSION);
    const t = await db.all(`SELECT name FROM sqlite_master WHERE name='t1'`);
    expect(t.length).toBe(0);
  });

  it('refuses a database newer than the app', async () => {
    const db = createNodeDb();
    await db.run('PRAGMA user_version = 99');
    await expect(migrate(db)).rejects.toThrow(/newer/);
  });

  it('enforces validation constraints', async () => {
    const db = createNodeDb();
    await migrate(db);
    await expect(db.run(`INSERT INTO water_intake (amount_ml, recorded_at) VALUES (-5, 1)`)).rejects.toThrow();
    await expect(db.run(`INSERT INTO reminders (id,title,schedule_type) VALUES ('x','','daily')`)).rejects.toThrow();
    await expect(db.run(`INSERT INTO reminders (id,title,schedule_type) VALUES ('x','t','bogus')`)).rejects.toThrow();
    await expect(db.run(`UPDATE user_preferences SET character_size = 5`)).rejects.toThrow();
    await expect(db.run(`INSERT INTO reminder_history (reminder_id, scheduled_at) VALUES ('nope', 1)`)).rejects.toThrow();
  });

  it('prevents duplicate history rows for the same reminder/time', async () => {
    const db = createNodeDb();
    await migrate(db);
    await db.run(`INSERT INTO reminders (id,title,schedule_type) VALUES ('r','t','daily')`);
    await db.run(`INSERT INTO reminder_history (reminder_id, scheduled_at) VALUES ('r', 100)`);
    await expect(db.run(`INSERT INTO reminder_history (reminder_id, scheduled_at) VALUES ('r', 100)`)).rejects.toThrow();
  });
});
