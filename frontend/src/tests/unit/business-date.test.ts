import { describe, expect, it } from 'vitest';
import { businessDate, businessDateAfter } from '../../shared/utils/businessDate';

describe('Vietnam business calendar', () => {
  it.each([
    ['2026-12-07T16:59:59Z', '2026-12-07'],
    ['2026-12-07T17:00:00Z', '2026-12-08'],
    ['2026-12-31T17:30:00Z', '2027-01-01'],
    ['2028-02-28T17:00:00Z', '2028-02-29'],
  ])('uses the business date at %s', (instant, expected) => {
    expect(businessDate(new Date(instant))).toBe(expected);
  });
  it('advances calendar days across month and year boundaries', () => {
    expect(businessDateAfter(30, new Date('2026-12-31T18:00:00Z'))).toBe('2027-01-31');
  });
});
