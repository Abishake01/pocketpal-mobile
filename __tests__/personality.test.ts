import {MESSAGES, pickMessage, EventKey, PersonalityId} from '../src/personality/messages';
import {CHARACTERS, MARVEL_HEROES, hasMovement} from '../src/characters/catalog';

describe('personality messages', () => {
  const events = Object.keys(MESSAGES.superhero) as EventKey[];

  it('has every required event with at least 3 local messages for each personality', () => {
    for (const p of Object.keys(MESSAGES) as PersonalityId[]) {
      for (const e of events) expect(MESSAGES[p][e].length).toBeGreaterThanOrEqual(3);
    }
    expect(events.sort()).toEqual(
      ['bedtime','customReminder','dailyGoal','focusEnd','focusStart','greeting','hydration','morning','screenTime','tap','taskDone'].sort(),
    );
  });

  it('includes the superhero lines from the spec', () => {
    const all = Object.values(MESSAGES.superhero).flat();
    for (const m of ["Ready for today's mission?", 'Every hero needs a little rest.', 'Mission accomplished!', 'Great work, partner!', 'Small steps make great heroes.', 'My spider-sense is tingling. Time for a break!'])
      expect(all).toContain(m);
  });

  it('never repeats the previous message when alternatives exist', () => {
    for (const e of events) {
      const first = pickMessage('superhero', e, undefined, () => 0);
      for (let i = 0; i < 20; i++) expect(pickMessage('superhero', e, first, () => i / 20)).not.toBe(first);
    }
  });

  it('is deterministic with a fixed rng and in range at the extremes', () => {
    expect(pickMessage('superhero', 'tap', undefined, () => 0)).toBe(MESSAGES.superhero.tap[0]);
    expect(pickMessage('superhero', 'tap', undefined, () => 0.999999)).toBe(MESSAGES.superhero.tap.slice(-1)[0]);
  });
});

describe('character catalog', () => {
  it('the original eight characters walk and hop but never swing, hang or crawl', () => {
    const old = CHARACTERS.filter(c => c.id !== 'spiderman' && c.group !== 'marvel');
    expect(old).toHaveLength(8);
    for (const c of old) {
      expect(c.capabilities).toEqual(expect.arrayContaining(['CAN_WALK', 'CAN_JUMP']));
      expect(c.capabilities).not.toContain('CAN_SWING');
      expect(hasMovement(c)).toBe(true);
    }
  });
  it('lists the 13 Marvel heroes separately, each with a signature power', () => {
    expect(MARVEL_HEROES).toHaveLength(13);
    for (const h of MARVEL_HEROES) {
      expect(h.power).toBeTruthy();
      expect(h.capabilities).toEqual(expect.arrayContaining(['CAN_WALK', 'CAN_JUMP']));
      expect(hasMovement(h)).toBe(true);
    }
    expect(MARVEL_HEROES.find(h => h.id === 'ironman')!.capabilities).toEqual(expect.arrayContaining(['CAN_FLY', 'CAN_SHOOT']));
    expect(MARVEL_HEROES.find(h => h.id === 'thor')!.capabilities).toEqual(expect.arrayContaining(['CAN_FLY', 'CAN_THROW']));
    expect(MARVEL_HEROES.find(h => h.id === 'hulk')!.capabilities).toContain('CAN_SMASH');
  });
  it('declares Spider-Man capabilities from the spec', () => {
    const s = CHARACTERS.find(c => c.id === 'spiderman')!;
    expect([...s.capabilities].sort()).toEqual(['CAN_HANG','CAN_JUMP','CAN_SHOW_REMINDERS','CAN_SLEEP','CAN_SWING','CAN_WALK','CAN_WALL_CRAWL']);
    expect(s.capabilities).not.toContain('CAN_FLY');
  });
});
