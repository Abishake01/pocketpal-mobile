export type Capability =
  | 'CAN_WALK' | 'CAN_JUMP' | 'CAN_SWING' | 'CAN_HANG' | 'CAN_WALL_CRAWL'
  | 'CAN_FLY' | 'CAN_TELEPORT' | 'CAN_SLEEP' | 'CAN_SHOW_REMINDERS'
  | 'CAN_FIGHT' | 'CAN_SHOOT' | 'CAN_THROW' | 'CAN_SMASH' | 'CAN_CAST' | 'CAN_SHRINK';

export interface CharacterInfo {
  id: string;
  name: string;
  emoji: string; // placeholder glyph for list rows
  capabilities: Capability[];
  blurb: string;
  /** 'marvel' heroes are listed in their own section and have signature powers. */
  group?: 'animal' | 'hero' | 'marvel';
  /** Marvel only: what the hero does, shown under the picker. */
  power?: string;
}

const basic: Capability[] = ['CAN_WALK', 'CAN_JUMP', 'CAN_SLEEP', 'CAN_SHOW_REMINDERS'];

/** Mirrors the native CharacterCatalog (Kotlin). A unit test keeps the two in sync. */
export const CHARACTERS: CharacterInfo[] = [
  {id: 'cat', name: 'Cute Cat', emoji: '🐱', capabilities: basic, blurb: 'Hops, waves and naps.'},
  {id: 'panda', name: 'Panda', emoji: '🐼', capabilities: basic, blurb: 'Calm and cuddly.'},
  {id: 'penguin', name: 'Penguin', emoji: '🐧', capabilities: basic, blurb: 'Cool under pressure.'},
  {id: 'dragon', name: 'Baby Dragon', emoji: '🐲', capabilities: basic, blurb: 'Tiny but fierce.'},
  {id: 'robot', name: 'Robot', emoji: '🤖', capabilities: basic, blurb: 'Beep boop reminders.'},
  {id: 'bunny', name: 'Bunny', emoji: '🐰', capabilities: basic, blurb: 'Soft and bouncy.'},
  {id: 'dino', name: 'Dinosaur', emoji: '🦖', capabilities: basic, blurb: 'Rawr (politely).'},
  {id: 'astronaut', name: 'Astronaut', emoji: '🧑‍🚀', capabilities: basic, blurb: 'Out of this world.'},
  {
    id: 'spiderman',
    name: 'Spider-Man',
    emoji: '🕷️',
    capabilities: ['CAN_WALK', 'CAN_JUMP', 'CAN_SWING', 'CAN_HANG', 'CAN_WALL_CRAWL', 'CAN_SLEEP', 'CAN_SHOW_REMINDERS'],
    blurb: 'Swings, crawls, hangs and jumps around your screen.',
  },
  {id: 'ironman', name: 'Iron Man', emoji: '🦾', group: 'marvel', capabilities: [...basic, 'CAN_FLY', 'CAN_SHOOT'], power: 'Flies up, across and down your screen on suit jets, firing repulsors.', blurb: 'Flies up, across and down your screen on suit jets, firing repulsors.'},
  {id: 'captainamerica', name: 'Captain America', emoji: '🛡️', group: 'marvel', capabilities: [...basic, 'CAN_THROW', 'CAN_FIGHT'], power: 'Throws the shield, runs after it and catches it on the rebound.', blurb: 'Throws the shield, runs after it and catches it on the rebound.'},
  {id: 'thor', name: 'Thor', emoji: '⚡', group: 'marvel', capabilities: [...basic, 'CAN_FLY', 'CAN_THROW'], power: 'Raises Mjolnir for lightning and electric waves, and flies with it.', blurb: 'Raises Mjolnir for lightning and electric waves, and flies with it.'},
  {id: 'hulk', name: 'Hulk', emoji: '💚', group: 'marvel', capabilities: [...basic, 'CAN_SMASH'], power: 'Always angry. Leaps up, punches the screen and leaves it cracked.', blurb: 'Always angry. Leaps up, punches the screen and leaves it cracked.'},
  {id: 'shehulk', name: 'She-Hulk', emoji: '💪', group: 'marvel', capabilities: [...basic, 'CAN_SMASH', 'CAN_FIGHT'], power: 'Smashes, brawls and leaps with style.', blurb: 'Smashes, brawls and leaps with style.'},
  {id: 'blackwidow', name: 'Black Widow', emoji: '🕷️', group: 'marvel', capabilities: [...basic, 'CAN_FIGHT'], power: 'Spins into fast combat combos and flips.', blurb: 'Spins into fast combat combos and flips.'},
  {id: 'hawkeye', name: 'Hawkeye', emoji: '🏹', group: 'marvel', capabilities: [...basic, 'CAN_SHOOT'], power: 'Never misses: arrows hit the bullseye every time.', blurb: 'Never misses: arrows hit the bullseye every time.'},
  {id: 'captainmarvel', name: 'Captain Marvel', emoji: '⭐', group: 'marvel', capabilities: [...basic, 'CAN_FLY', 'CAN_SHOOT'], power: 'Flies fast and fires photon blasts.', blurb: 'Flies fast and fires photon blasts.'},
  {id: 'blackpanther', name: 'Black Panther', emoji: '🐾', group: 'marvel', capabilities: [...basic, 'CAN_FIGHT'], power: 'Silent, agile and powerful in a fight.', blurb: 'Silent, agile and powerful in a fight.'},
  {id: 'doctorstrange', name: 'Doctor Strange', emoji: '🔮', group: 'marvel', capabilities: [...basic, 'CAN_CAST', 'CAN_FLY'], power: 'Opens portals, casts spells and floats.', blurb: 'Opens portals, casts spells and floats.'},
  {id: 'antman', name: 'Ant-Man', emoji: '🐜', group: 'marvel', capabilities: [...basic, 'CAN_SHRINK', 'CAN_FIGHT'], power: 'Shrinks to tiny size and grows back.', blurb: 'Shrinks to tiny size and grows back.'},
  {id: 'wasp', name: 'Wasp', emoji: '🐝', group: 'marvel', capabilities: [...basic, 'CAN_SHRINK', 'CAN_FLY', 'CAN_SHOOT'], power: 'Shrinks, flies on wings and fires stings.', blurb: 'Shrinks, flies on wings and fires stings.'},
  {id: 'vision', name: 'Vision', emoji: '💎', group: 'marvel', capabilities: [...basic, 'CAN_FLY', 'CAN_SHOOT'], power: 'Floats, flies and fires a beam from the mind stone.', blurb: 'Floats, flies and fires a beam from the mind stone.'},
];

/** Marvel heroes (personal-use art; the names and likenesses belong to their owners). */
export const MARVEL_HEROES = CHARACTERS.filter(c => c.group === 'marvel');
/** Animals + Spider-Man: what onboarding offers. */
export const CORE_CHARACTERS = CHARACTERS.filter(c => c.group !== 'marvel');

export const hasMovement = (c: CharacterInfo) =>
  c.capabilities.some(x => ['CAN_JUMP', 'CAN_SWING', 'CAN_HANG', 'CAN_WALL_CRAWL', 'CAN_FLY', 'CAN_TELEPORT', 'CAN_FIGHT', 'CAN_SHOOT', 'CAN_THROW', 'CAN_SMASH', 'CAN_CAST', 'CAN_SHRINK'].includes(x));
