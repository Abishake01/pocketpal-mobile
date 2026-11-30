export type Capability =
  | 'CAN_WALK' | 'CAN_JUMP' | 'CAN_SWING' | 'CAN_HANG' | 'CAN_WALL_CRAWL'
  | 'CAN_FLY' | 'CAN_TELEPORT' | 'CAN_SLEEP' | 'CAN_SHOW_REMINDERS';

export interface CharacterInfo {
  id: string;
  name: string;
  emoji: string; // placeholder glyph for list rows
  capabilities: Capability[];
  blurb: string;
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
];

export const hasMovement = (c: CharacterInfo) =>
  c.capabilities.some(x => ['CAN_JUMP', 'CAN_SWING', 'CAN_HANG', 'CAN_WALL_CRAWL', 'CAN_FLY', 'CAN_TELEPORT'].includes(x));
