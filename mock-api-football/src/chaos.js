import { config } from './config.js';
import { rngFor } from './rng.js';

export const CANCELLED = 'CANCELLED';
export const NO_SCORE = 'NO_SCORE';
export const GOAL_TAKEN_BACK = 'GOAL_TAKEN_BACK';

export const CORRECTION_DELAY_MINUTES = 20;

export function chaosOf(fixtureId) {
  if (!config.chaos) {
    return null;
  }
  const roll = rngFor('chaos', fixtureId)();
  if (roll < 0.04) {
    return CANCELLED;
  }
  if (roll < 0.07) {
    return NO_SCORE;
  }
  return roll < 0.12 ? GOAL_TAKEN_BACK : null;
}

