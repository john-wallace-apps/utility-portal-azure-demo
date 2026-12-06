import { describe, expect, it } from 'vitest';
import {
  amountDueText, fileLabel, formatDay, formatInstant, formatInstantDay, formatInstantLong, formatMoney, formatMonth, formatPeriod, greeting, isOpen,
  nothingOwed, openRequestsLine, paymentMethodPhrase, REQUEST_STATUS_TEXT, requestChip, TIMELINE_STEP_TEXT,
} from './display';

describe('money (the contract decimal string, never a float)', () => {
  it.each([
    ['128.47', '$128.47'],
    ['0.00', '$0.00'],
    ['1234.50', '$1,234.50'],
    ['1234567.89', '$1,234,567.89'],
    ['-5.00', '-$5.00'],
    ['-0.00', '$0.00'],
    ['007.10', '$7.10'],
  ])('%s → %s', (amount, shown) => expect(formatMoney(amount)).toBe(shown));

  it('keeps cents a float would lose', () => expect(formatMoney('9007199254740993.01')).toBe('$9,007,199,254,740,993.01'));

  it('nothing is owed at zero or below', () => {
    expect(nothingOwed('0.00')).toBe(true);
    expect(nothingOwed('-12.40')).toBe(true);
    expect(nothingOwed('0.01')).toBe(false);
    expect(nothingOwed('128.47')).toBe(false);
  });

  it('shows a negative balance as a credit', () => {
    expect(amountDueText('-12.40')).toBe('$12.40 credit');
    expect(amountDueText('0.00')).toBe('$0.00');
    expect(amountDueText('128.47')).toBe('$128.47');
  });
});

describe('days and times', () => {
  // The suite runs in whatever zone the machine has; a calendar day must never shift.
  it('formats a calendar day without a zone shift', () => {
    expect(formatDay('2026-12-18', 'long')).toBe('December 18');
    expect(formatDay('2026-12-01')).toBe('Dec 1');
    expect(formatDay('2026-12-02', 'shortYear')).toBe('Dec 2, 2026');
    expect(formatPeriod('2026-10-29', '2026-11-26')).toBe('Oct 29 – Nov 26');
    expect(formatMonth('2026-11')).toBe('November');
    expect(formatMonth('2026-11', true)).toBe('November 2026');
  });

  it('shows instants in Eastern time', () => {
    expect(formatInstant('2026-12-04T14:15:02Z')).toBe('Dec 4, 9:15 AM');
    // 02:00 UTC on Dec 3 is still Dec 2 in New York.
    expect(formatInstantDay('2026-12-03T02:00:00Z')).toBe('Dec 2');
    expect(formatInstantLong('2026-12-04T14:14:05Z')).toBe('December 4 at 9:14 AM');
  });

  it('greets by the Eastern clock', () => {
    expect(greeting(new Date('2026-12-05T16:59:00Z'))).toBe('Good morning'); // 11:59 EST
    expect(greeting(new Date('2026-12-05T17:00:00Z'))).toBe('Good afternoon'); // 12:00
    expect(greeting(new Date('2026-12-05T22:59:00Z'))).toBe('Good afternoon'); // 17:59
    expect(greeting(new Date('2026-12-05T23:00:00Z'))).toBe('Good evening'); // 18:00
    expect(greeting(new Date('2026-12-06T04:59:00Z'))).toBe('Good evening'); // 23:59
    expect(greeting(new Date('2026-12-06T05:00:00Z'))).toBe('Good morning'); // 00:00
  });
});

describe('labels', () => {
  it('names every request status, and only CONFIRMED and REJECTED close a request', () => {
    expect(REQUEST_STATUS_TEXT).toEqual({
      SUBMITTED: 'Submitted', CHECKED: 'Checked', SENT_TO_BILLING: 'Sent to billing system',
      CONFIRMED: 'Confirmed by billing system', REJECTED: 'Rejected by billing system',
    });
    expect(['SUBMITTED', 'CHECKED', 'SENT_TO_BILLING'].every((s) => isOpen(s as never))).toBe(true);
    expect(isOpen('CONFIRMED')).toBe(false);
    expect(isOpen('REJECTED')).toBe(false);
    expect(requestChip('SENT_TO_BILLING')).toEqual({ label: 'In progress', tone: 'pending' });
    expect(requestChip('CONFIRMED')).toEqual({ label: 'Completed', tone: 'success' });
    expect(requestChip('REJECTED')).toEqual({ label: 'Rejected', tone: 'error' });
  });

  it('words the timeline steps from the status text, overriding only CHECKED and CONFIRMED', () => {
    expect(TIMELINE_STEP_TEXT).toEqual({
      ...REQUEST_STATUS_TEXT, CHECKED: 'Address and dates checked', CONFIRMED: 'Confirmed',
    });
  });

  it('counts open requests from the count, naming the newest', () => {
    expect(openRequestsLine(0, null)).toBe('No open requests');
    expect(openRequestsLine(1, 'MOVE')).toBe('1 open request: move service');
    expect(openRequestsLine(3, 'STOP')).toBe('3 open requests, newest: stop service');
  });

  it('labels files and methods', () => {
    expect(fileLabel('PAY-20261202.csv')).toBe('PAY-20261202');
    expect(paymentMethodPhrase('BANK_BILL_PAY')).toBe('bank bill pay');
    expect(paymentMethodPhrase('ACH')).toBe('ACH');
    expect(paymentMethodPhrase('LOCKBOX')).toBe('lockbox');
  });
});
