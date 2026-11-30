export type EventKey =
  | 'morning' | 'screenTime' | 'hydration' | 'focusStart' | 'focusEnd' | 'customReminder'
  | 'taskDone' | 'dailyGoal' | 'bedtime' | 'tap' | 'greeting';

export type PersonalityId = 'friendly' | 'superhero';

/** Locally stored, offline message sets. No network or LLM involved. */
export const MESSAGES: Record<PersonalityId, Record<EventKey, string[]>> = {
  superhero: {
    morning: ['Ready for today\'s mission?', 'Rise and shine, hero! Today\'s mission awaits.', 'Good morning, partner. Let\'s make today count.'],
    screenTime: [
      'Hey, buddy! You\'ve been using your phone for 30 minutes. Even superheroes need a break!',
      'My spider-sense is tingling. Time for a break!',
      'My spider-sense says your eyes need some rest.',
    ],
    hydration: ['Hydration time! Superheroes need water too.', 'Saving the world can wait. Drink some water!', 'Even heroes run on water. Sip up!'],
    focusStart: ['Stealth mode on. I\'ll keep quiet while you focus.', 'Focus time. I\'ve got your back.', 'Eyes on the mission. I\'ll stay out of your way.'],
    focusEnd: ['Mission accomplished!', 'Focus session complete. Great work, partner!', 'You did it! That\'s how heroes get things done.'],
    customReminder: ['Mission alert!', 'Heads up, partner: it\'s time!', 'Your mission is calling.'],
    taskDone: ['Great work, partner!', 'Mission accomplished!', 'One more win for the team.'],
    dailyGoal: ['Daily goal complete. Small steps make great heroes.', 'You hit today\'s goal. Hero material!', 'Goal reached. Mission accomplished!'],
    bedtime: ['Mission complete for today. Time to recharge!', 'Every hero needs a little rest.', 'Lights out, hero. Tomorrow needs you rested.'],
    greeting: ['Hi!', 'Hey, buddy!', 'Hello there!', 'Hi! Need anything?'],
    tap: ['Your friendly neighborhood companion is here.', 'Small steps make great heroes.', 'Need anything, partner?', 'Hang in there. I\'m right here!'],
  },
  friendly: {
    morning: ['Good morning! Ready for a great day?', 'Hello, sunshine!', 'Morning! I\'m glad you\'re here.'],
    screenTime: ['You\'ve been on your phone for a while. How about a little break?', 'Time to rest your eyes for a minute.', 'A short break will do you good.'],
    hydration: ['Water break! Your body needs hydration.', 'Stay hydrated, friend!', 'I just drank some water. Your turn!'],
    focusStart: ['Focus time. I\'ll be quiet.', 'You\'ve got this. I\'ll stay out of the way.', 'Good luck with your focus session.'],
    focusEnd: ['Focus session complete. Nice work!', 'You did it!', 'Great focus today.'],
    customReminder: ['Friendly reminder!', 'Just a nudge: it\'s time.', 'Here\'s your reminder.'],
    taskDone: ['Nice job!', 'Well done!', 'Another one done.'],
    dailyGoal: ['You reached your goal today!', 'Goal complete. Proud of you!', 'Today\'s goal: done.'],
    bedtime: ['It\'s getting late. Time to wind down.', 'Sleep well!', 'Rest up for tomorrow.'],
    greeting: ['Hi!', 'Hello!', 'Hi there!', 'Hey you!'],
    tap: ['Hi there!', 'I\'m happy to see you.', 'Hello!'],
  },
};

/** Picks a message for [event], never repeating [last] when an alternative exists. [rng] is injectable for tests. */
export function pickMessage(p: PersonalityId, event: EventKey, last?: string, rng: () => number = Math.random): string {
  const pool = MESSAGES[p]?.[event] ?? MESSAGES.friendly[event];
  const options = pool.length > 1 && last ? pool.filter(m => m !== last) : pool;
  return options[Math.min(options.length - 1, Math.floor(rng() * options.length))];
}
