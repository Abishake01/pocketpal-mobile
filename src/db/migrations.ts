export interface Migration {
  version: number;
  name: string;
  statements: string[];
}

/**
 * Append-only. Never edit a shipped migration; add a new version.
 * Timestamps are epoch milliseconds (INTEGER). Booleans are 0/1.
 * JSON columns hold validated JSON text.
 */
export const migrations: Migration[] = [
  {
    version: 1,
    name: 'initial_schema',
    statements: [
      `CREATE TABLE characters (
        id TEXT PRIMARY KEY NOT NULL,
        name TEXT NOT NULL,
        asset_path TEXT NOT NULL,
        animation_config TEXT NOT NULL CHECK (json_valid(animation_config)),
        personality TEXT NOT NULL DEFAULT 'friendly'
          CHECK (personality IN ('friendly','funny','motivational','calm','playful')),
        is_unlocked INTEGER NOT NULL DEFAULT 1 CHECK (is_unlocked IN (0,1))
      )`,
      `CREATE TABLE user_preferences (
        id INTEGER PRIMARY KEY CHECK (id = 1),
        active_character_id TEXT NOT NULL DEFAULT 'cat' REFERENCES characters(id),
        companion_name TEXT NOT NULL DEFAULT 'Pal',
        character_size INTEGER NOT NULL DEFAULT 96 CHECK (character_size BETWEEN 48 AND 256),
        character_opacity REAL NOT NULL DEFAULT 1.0 CHECK (character_opacity BETWEEN 0.2 AND 1.0),
        overlay_position TEXT NOT NULL DEFAULT '{"x":0,"y":400}' CHECK (json_valid(overlay_position)),
        overlay_enabled INTEGER NOT NULL DEFAULT 0 CHECK (overlay_enabled IN (0,1)),
        display_mode TEXT NOT NULL DEFAULT 'bubble' CHECK (display_mode IN ('bubble','hanging','walking')),
        quiet_hours TEXT NOT NULL DEFAULT '{"enabled":true,"start":"22:30","end":"07:00"}' CHECK (json_valid(quiet_hours)),
        theme TEXT NOT NULL DEFAULT 'system' CHECK (theme IN ('system','light','dark'))
      )`,
      `CREATE TABLE reminders (
        id TEXT PRIMARY KEY NOT NULL,
        title TEXT NOT NULL CHECK (length(title) > 0),
        description TEXT NOT NULL DEFAULT '',
        category TEXT NOT NULL DEFAULT 'custom',
        schedule_type TEXT NOT NULL CHECK (schedule_type IN
          ('one_time','every_minutes','every_hours','daily','weekly','weekdays','after_usage')),
        interval_minutes INTEGER CHECK (interval_minutes IS NULL OR interval_minutes > 0),
        scheduled_time TEXT,
        repeat_days TEXT NOT NULL DEFAULT '[]' CHECK (json_valid(repeat_days)),
        active_hours TEXT CHECK (active_hours IS NULL OR json_valid(active_hours)),
        animation_type TEXT NOT NULL DEFAULT 'reminder',
        snooze_duration INTEGER NOT NULL DEFAULT 10 CHECK (snooze_duration > 0),
        priority INTEGER NOT NULL DEFAULT 1 CHECK (priority BETWEEN 0 AND 3),
        enabled INTEGER NOT NULL DEFAULT 1 CHECK (enabled IN (0,1)),
        is_builtin INTEGER NOT NULL DEFAULT 0 CHECK (is_builtin IN (0,1))
      )`,
      `CREATE INDEX idx_reminders_enabled ON reminders(enabled, schedule_type)`,
      `CREATE TABLE reminder_history (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        reminder_id TEXT NOT NULL REFERENCES reminders(id) ON DELETE CASCADE,
        scheduled_at INTEGER NOT NULL,
        triggered_at INTEGER,
        completed_at INTEGER,
        status TEXT NOT NULL DEFAULT 'pending'
          CHECK (status IN ('pending','triggered','completed','snoozed','skipped','missed','dismissed')),
        UNIQUE (reminder_id, scheduled_at)
      )`,
      `CREATE INDEX idx_history_scheduled ON reminder_history(scheduled_at)`,
      `CREATE TABLE screen_usage_sessions (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        started_at INTEGER NOT NULL,
        ended_at INTEGER,
        active_duration INTEGER NOT NULL DEFAULT 0 CHECK (active_duration >= 0),
        application_package TEXT
      )`,
      `CREATE INDEX idx_sessions_started ON screen_usage_sessions(started_at)`,
      `CREATE INDEX idx_sessions_pkg ON screen_usage_sessions(application_package)`,
      `CREATE TABLE daily_usage_summary (
        date TEXT PRIMARY KEY NOT NULL,
        total_screen_time INTEGER NOT NULL DEFAULT 0 CHECK (total_screen_time >= 0),
        longest_session INTEGER NOT NULL DEFAULT 0 CHECK (longest_session >= 0),
        breaks_taken INTEGER NOT NULL DEFAULT 0 CHECK (breaks_taken >= 0)
      )`,
      `CREATE TABLE water_intake (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        amount_ml INTEGER NOT NULL CHECK (amount_ml > 0 AND amount_ml <= 5000),
        recorded_at INTEGER NOT NULL
      )`,
      `CREATE INDEX idx_water_recorded ON water_intake(recorded_at)`,
      `CREATE TABLE focus_sessions (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        planned_duration INTEGER NOT NULL CHECK (planned_duration > 0),
        actual_duration INTEGER NOT NULL DEFAULT 0 CHECK (actual_duration >= 0),
        started_at INTEGER NOT NULL,
        completed_at INTEGER,
        status TEXT NOT NULL DEFAULT 'running' CHECK (status IN ('running','completed','cancelled'))
      )`,
      `CREATE INDEX idx_focus_started ON focus_sessions(started_at)`,
      `CREATE TABLE excluded_applications (
        package_name TEXT PRIMARY KEY NOT NULL,
        application_name TEXT NOT NULL,
        hide_overlay INTEGER NOT NULL DEFAULT 1 CHECK (hide_overlay IN (0,1)),
        exclude_usage INTEGER NOT NULL DEFAULT 0 CHECK (exclude_usage IN (0,1)),
        suppress_reminders INTEGER NOT NULL DEFAULT 0 CHECK (suppress_reminders IN (0,1))
      )`,
    ],
  },
];

const CHARACTERS: Array<[string, string, string]> = [
  ['cat', 'Cute Cat', 'playful'],
  ['panda', 'Panda', 'calm'],
  ['penguin', 'Penguin', 'friendly'],
  ['dragon', 'Baby Dragon', 'motivational'],
  ['robot', 'Robot', 'funny'],
  ['bunny', 'Bunny', 'friendly'],
  ['dino', 'Dinosaur', 'playful'],
  ['astronaut', 'Astronaut', 'motivational'],
];
const ANIMATION_STATES = ['idle','sleeping','walking','swinging','hanging','jumping','happy','sad','drinking','exercising','waving','reminder','celebrating'];

migrations.push({
  version: 2,
  name: 'seed_characters_and_preferences',
  statements: [
    ...CHARACTERS.map(
      ([id, name, personality]) =>
        `INSERT INTO characters (id, name, asset_path, animation_config, personality, is_unlocked) VALUES ('${id}', '${name}', 'characters/${id}', '${JSON.stringify({states: ANIMATION_STATES, fps: 12})}', '${personality}', 1)`,
    ),
    `INSERT INTO user_preferences (id) VALUES (1)`,
  ],
});

// v3: what the reminder editor needs (custom bubble message, sound/vibration, start date) and an index for completion stats.
migrations.push({
  version: 3,
  name: 'reminder_editor_columns',
  statements: [
    `ALTER TABLE reminders ADD COLUMN message TEXT NOT NULL DEFAULT ''`,
    `ALTER TABLE reminders ADD COLUMN sound INTEGER NOT NULL DEFAULT 1 CHECK (sound IN (0,1))`,
    `ALTER TABLE reminders ADD COLUMN vibrate INTEGER NOT NULL DEFAULT 1 CHECK (vibrate IN (0,1))`,
    `ALTER TABLE reminders ADD COLUMN start_date INTEGER`,
    `ALTER TABLE reminders ADD COLUMN sort_order INTEGER NOT NULL DEFAULT 0`,
    `CREATE INDEX idx_history_status ON reminder_history(status, triggered_at)`,
  ],
});

export const LATEST_VERSION = migrations[migrations.length - 1].version;
