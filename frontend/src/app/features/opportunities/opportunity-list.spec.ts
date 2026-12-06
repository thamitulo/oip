import { daysToClose } from './opportunity-list.component';

describe('opportunity search: time to close', () => {
  it('turns the chosen option into minimum or maximum days left', () => {
    expect(daysToClose(null, null)).toEqual({});
    expect(daysToClose('min:14', null)).toEqual({ minDaysToClose: 14 });
    expect(daysToClose('max:7', null)).toEqual({ maxDaysToClose: 7 });
    expect(daysToClose('custom', 45)).toEqual({ minDaysToClose: 45 });
    expect(daysToClose('custom', null)).toEqual({});
    expect(daysToClose('custom', 999)).toEqual({});
  });
});
