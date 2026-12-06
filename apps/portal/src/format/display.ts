import type { components } from '../api/generated/schema';

// The portal's display copy and formatting for account data (NIS-9). The API sends data only
// (account-api.md: "data, no display copy"), so every label lives here, once: Overview, Billing and
// the request status page (NIS-11) import from this file instead of writing their own.

type Schemas = components['schemas'];
export type RequestType = Schemas['RequestType'];
export type RequestStatus = Schemas['RequestStatus'];
export type PaymentMethod = Schemas['PaymentMethod'];
export type RejectReasonCode = Schemas['RejectReasonCode'];
type Address = Schemas['Address'];
type ServiceRequestDetails = Schemas['ServiceRequestDetails'];
export type PaymentRunStatus = Schemas['PaymentRun']['status'];
export type QuarantineReasonCode = Schemas['QuarantinedRow']['reasonCode'];

// Times are shown in America/New_York, not the viewer's zone: John, 2026-12-05 ("1. fixed Eastern
// time"), a deliberate change to NIS-4's "browser's time zone". Payment.postedOn is already a New
// York business day, so the feed's times and days agree, and tests are stable on a UTC CI runner.
export const DISPLAY_TIME_ZONE = 'America/New_York';

// ---- Money: the contract's decimal string ("-?\d+\.\d{2}"), never a float ----

const MONEY = /^(-?)(\d+)\.(\d{2})$/;

/** "1234.50" → "$1,234.50"; "-5.00" → "-$5.00". Works on the string; never parses to a number. */
export function formatMoney(amount: string): string {
  const m = MONEY.exec(amount);
  if (!m) return amount;
  const [, sign, whole, cents] = m;
  const grouped = whole.replace(/^0+(?=\d)/, '').replace(/\B(?=(\d{3})+(?!\d))/g, ',');
  return `${sign && !isZero(amount) ? '-' : ''}$${grouped}.${cents}`;
}

function isZero(amount: string): boolean {
  return /^-?0+\.00$/.test(amount);
}

/** True for "0.00" and any negative amount: nothing is owed. */
export function nothingOwed(amount: string): boolean {
  return isZero(amount) || amount.startsWith('-');
}

/** A negative balance is a credit: "-12.40" → "$12.40 credit". */
export function formatCredit(amount: string): string {
  return `${formatMoney(amount.replace(/^-/, ''))} credit`;
}

/** An account balance as shown: "$128.47", "$0.00", or "$12.40 credit" when negative. */
export function amountDueText(amount: string): string {
  return amount.startsWith('-') && !isZero(amount) ? formatCredit(amount) : formatMoney(amount);
}

// ---- Days (format: date) and times (format: date-time) ----

/** A "YYYY-MM-DD" calendar day as a Date at UTC midnight, formatted in UTC, so it never shifts a day. */
function dayAsUtc(day: string): Date {
  const [y, m, d] = day.split('-').map(Number);
  return new Date(Date.UTC(y, m - 1, d));
}

const dayFormats = {
  long: { month: 'long', day: 'numeric' },
  short: { month: 'short', day: 'numeric' },
  shortYear: { month: 'short', day: 'numeric', year: 'numeric' },
} as const satisfies Record<string, Intl.DateTimeFormatOptions>;

/** "2026-12-18" → "December 18" (long), "Dec 18" (short) or "Dec 18, 2026" (shortYear). */
export function formatDay(day: string, style: keyof typeof dayFormats = 'short'): string {
  return dayAsUtc(day).toLocaleDateString('en-US', { ...dayFormats[style], timeZone: 'UTC' });
}

/** A service period: "Oct 29 – Nov 26". */
export function formatPeriod(start: string, end: string): string {
  return `${formatDay(start)} – ${formatDay(end)}`;
}

/** "2026-11" → "November" (or "November 2026" with the year). */
export function formatMonth(month: string, withYear = false): string {
  return dayAsUtc(`${month}-01`).toLocaleDateString('en-US', { month: 'long', ...(withYear && { year: 'numeric' }), timeZone: 'UTC' });
}

/** An instant as its Eastern day: "Nov 28". */
export function formatInstantDay(instant: string): string {
  return new Date(instant).toLocaleDateString('en-US', { month: 'short', day: 'numeric', timeZone: DISPLAY_TIME_ZONE });
}

/** An instant as its Eastern day and time: "Dec 4, 9:15 AM". */
export function formatInstant(instant: string): string {
  return new Date(instant).toLocaleString('en-US', {
    month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit', timeZone: DISPLAY_TIME_ZONE,
  });
}

/** An instant as its Eastern time of day: "2:06 AM". */
export function formatClock(instant: string): string {
  return new Date(instant).toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit', timeZone: DISPLAY_TIME_ZONE });
}

/** Whole seconds between two instants: "41 s". */
export function formatDuration(start: string, end: string): string {
  return `${Math.round((Date.parse(end) - Date.parse(start)) / 1000)} s`;
}

/** An instant as a sentence's Eastern day and time: "December 4 at 9:14 AM". */
export function formatInstantLong(instant: string): string {
  const d = new Date(instant);
  const day = d.toLocaleDateString('en-US', { month: 'long', day: 'numeric', timeZone: DISPLAY_TIME_ZONE });
  const time = d.toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit', timeZone: DISPLAY_TIME_ZONE });
  return `${day} at ${time}`;
}

/** "Good morning" before noon, "Good afternoon" before 6 PM, else "Good evening", by the Eastern clock. */
export function greeting(now: Date = new Date()): string {
  const hour = Number(new Intl.DateTimeFormat('en-US', { hour: 'numeric', hourCycle: 'h23', timeZone: DISPLAY_TIME_ZONE }).format(now));
  if (hour < 12) return 'Good morning';
  if (hour < 18) return 'Good afternoon';
  return 'Good evening';
}

/** The bank file a payment arrived in, as the customer sees it: "PAY-20261202.csv" → "PAY-20261202". */
export function fileLabel(fileName: string): string {
  return fileName.replace(/\.csv$/i, '');
}

// ---- Labels ----

/** One place and day of a request: "42 Elm Street, Columbus · Dec 19" (the status page and the ops queue). */
export function placeLine(address: Address, day: string): string {
  return `${address.line1}, ${address.city} · ${formatDay(day)}`;
}

export const REQUEST_TYPE_TITLES: Record<RequestType, string> = { START: 'Start service', STOP: 'Stop service', MOVE: 'Move service' };

export const REQUEST_STATUS_TEXT: Record<RequestStatus, string> = {
  SUBMITTED: 'Submitted',
  CHECKED: 'Checked',
  SENT_TO_BILLING: 'Sent to billing system',
  CONFIRMED: 'Confirmed by billing system',
  REJECTED: 'Rejected by billing system',
};

/**
 * The status page's timeline steps (NIS-11): the status text, with the two the design words
 * differently on a timeline. "Checked" alone says less than what was checked, and "· we'll email you" is
 * added by the timeline only when the customer asked for email: it reflects notifyEmail, not a sent
 * email (NIS-49 W1).
 */
export const TIMELINE_STEP_TEXT: Record<RequestStatus, string> = {
  ...REQUEST_STATUS_TEXT,
  CHECKED: 'Address and dates checked',
  CONFIRMED: 'Confirmed',
};

/** Still waiting on the billing system (not CONFIRMED or REJECTED). */
export function isOpen(status: RequestStatus): boolean {
  return status !== 'CONFIRMED' && status !== 'REJECTED';
}

export type ChipTone = 'pending' | 'success' | 'error' | 'neutral';

export function requestChip(status: RequestStatus): { label: string; tone: ChipTone } {
  if (status === 'CONFIRMED') return { label: 'Completed', tone: 'success' };
  if (status === 'REJECTED') return { label: 'Rejected', tone: 'error' };
  return { label: 'In progress', tone: 'pending' };
}

export const PAYMENT_METHOD_LABELS: Record<PaymentMethod, string> = { BANK_BILL_PAY: 'Bank bill pay', ACH: 'ACH', LOCKBOX: 'Lockbox' };

/** The method inside a sentence: "bank bill pay", "ACH", "lockbox". */
export function paymentMethodPhrase(method: PaymentMethod): string {
  return method === 'ACH' ? 'ACH' : PAYMENT_METHOD_LABELS[method].toLowerCase();
}

/** "No open requests", "1 open request: move service", "3 open requests, newest: move service". */
export function openRequestsLine(count: number, newestType: RequestType | null): string {
  if (count === 0) return 'No open requests';
  const newest = newestType ? REQUEST_TYPE_TITLES[newestType].toLowerCase() : null;
  if (count === 1) return newest ? `1 open request: ${newest}` : '1 open request';
  return newest ? `${count} open requests, newest: ${newest}` : `${count} open requests`;
}

// ---- Ops (NIS-12) ----

/** The clerk's label for each reject reason. What the CUSTOMER sees is generated from the contract
 * (api/generated/rejectReasons.ts), never written here. */
export const REJECT_REASON_LABELS: Record<RejectReasonCode, string> = {
  ADDRESS_NOT_SERVICEABLE: 'Address not serviceable',
  DATE_UNAVAILABLE: 'Date unavailable',
  ACCOUNT_ISSUE: 'Account issue',
  OTHER: 'Other',
};

/** Where and when, per request type: what a clerk needs to judge "not serviceable" or "date unavailable". */
export function detailLines(d: ServiceRequestDetails): string[] {
  if (d.type === 'MOVE') return [`From ${placeLine(d.stop.address, d.stop.date)}`, `To ${placeLine(d.start.address, d.start.date)}`];
  if (d.type === 'STOP') return [`Stop at ${placeLine(d.stop.address, d.stop.date)}`];
  return [`Start at ${placeLine(d.start.address, d.start.date)}`];
}

/** The ops text for each quarantine reason, VERBATIM from docs/contracts/payment-file.md "Row outcomes
 * and reason codes" (the contract: "the portal maps them to its texts"). the test parses that
 * table and fails if this map, the doc or the API's enum disagree: quarantineReasons.test.ts (NIS-13). */
export const QUARANTINE_REASON_TEXT: Record<QuarantineReasonCode, string> = {
  DUPLICATE_PAYMENT_ID: 'Duplicate payment ID (already posted)',
  ACCOUNT_NOT_FOUND: 'Account not found in billing system',
  BAD_AMOUNT: "Amount is missing or isn't a valid positive amount",
  BAD_DATE: 'Payment date is missing, malformed or in the future',
  BAD_METHOD: 'Unknown payment method',
  BAD_ROW: 'Row is malformed (wrong number of columns or a bad payment ID)',
};

/** A code the portal does not know yet shows as itself, never a blank (NIS-7). */
export function quarantineReasonText(code: string): string {
  return (QUARANTINE_REASON_TEXT as Record<string, string>)[code] ?? code;
}

/** A payment run's status chip. "bad header": payment-file.md "Run status" (REJECTED: bad header). */
export function paymentRunChip(status: PaymentRunStatus): { label: string; tone: ChipTone } {
  if (status === 'POSTED') return { label: 'Posted', tone: 'success' };
  if (status === 'NEEDS_REVIEW') return { label: 'Needs review', tone: 'pending' };
  if (status === 'REJECTED') return { label: 'Rejected · bad header', tone: 'error' };
  return { label: 'Processing', tone: 'neutral' };
}

/** A count, or an em dash when the API has none (a rejected or running file). */
export function countOrDash(n: number | null | undefined): string {
  return n === null || n === undefined ? '—' : n.toLocaleString('en-US');
}
