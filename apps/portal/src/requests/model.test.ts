import { describe, expect, it } from 'vitest';
import { schemas } from '../api/generated/schemas';
import { emptyForm, formatDate, toBody, validate, type WizardForm } from './model';

const today = '2026-12-05';
const lakeview = { line1: '118 Lakeview Drive', line2: '', city: 'New Albany', state: 'OH', postalCode: '43054' };

const start: WizardForm = { ...emptyForm, type: 'START', startAddress: lakeview, startDate: '2026-12-19', phone: '(614) 555-0142' };
const stop: WizardForm = { ...emptyForm, type: 'STOP', stopAddressId: 'SA-0001', stopDate: '2026-12-19', finalReading: 'REMOTE' };
const move: WizardForm = { ...emptyForm, type: 'MOVE', stopAddressId: 'SA-0001', stopDate: '2026-12-19', startAddress: lakeview, startDate: '2026-12-19' };

type Schema = { required?: readonly string[]; properties?: Record<string, unknown>; $ref?: string };

/** Every `required` field of the contract schema is present, recursively through local $refs. */
function missingRequired(value: unknown, schema: Schema, path = ''): string[] {
  const resolved = schema.$ref ? (schemas[schema.$ref.split('/').pop() as keyof typeof schemas] as Schema) : schema;
  const obj = value as Record<string, unknown>;
  const missing = (resolved.required ?? []).filter((k) => obj[k] === undefined).map((k) => `${path}/${k}`);
  for (const [k, sub] of Object.entries(resolved.properties ?? {})) {
    if (obj[k] !== null && typeof obj[k] === 'object') missing.push(...missingRequired(obj[k], sub as Schema, `${path}/${k}`));
  }
  return missing;
}

describe('validate', () => {
  it('passes each complete type', () => {
    expect(validate(start, today)).toEqual({});
    expect(validate(stop, today)).toEqual({});
    expect(validate(move, today)).toEqual({});
  });

  it('keys messages by body pointer, with the contract limits', () => {
    const errors = validate({ ...start, startAddress: { ...lakeview, state: 'Ohio', postalCode: '4305' }, phone: '' }, today);
    expect(errors).toEqual({
      '/start/address/state': 'Use the 2-letter state code, like OH.',
      '/start/address/postalCode': 'Enter a 5-digit ZIP code.',
      '/meterAccess/phone': 'Enter a contact phone.',
    });
  });

  it('accepts a lowercase state, as sent uppercased', () => {
    expect(validate({ ...start, startAddress: { ...lakeview, state: 'oh' } }, today)).toEqual({});
    expect(toBody({ ...start, startAddress: { ...lakeview, state: 'oh' } })).toMatchObject({ start: { address: { state: 'OH' } } });
  });

  it('reads max lengths from the contract', () => {
    const notes = 'x'.repeat((schemas.MeterAccess.properties.notes as { maxLength: number }).maxLength + 1);
    expect(validate({ ...start, notes }, today)['/meterAccess/notes']).toMatch(/300 characters or fewer/);
  });

  it('refuses today and the past; accepts tomorrow', () => {
    expect(validate({ ...move, stopDate: today }, today)['/stop/date']).toBe('The stop date must be in the future.');
    expect(validate({ ...move, startDate: '2026-11-30' }, today)['/start/date']).toBe('The start date must be in the future.');
    expect(validate({ ...move, startDate: '2026-12-06', stopDate: '2026-12-06' }, today)).toEqual({});
    expect(validate({ ...move, startDate: '' }, today)['/start/date']).toBe('Choose a start date.');
  });

  it('STOP needs the final reading, and a forwarding address only when mailed', () => {
    expect(validate({ ...stop, finalReading: '' }, today)).toEqual({ '/finalReading': 'Choose how the final reading is taken.' });
    const mailed = validate({ ...stop, finalBillDelivery: 'MAIL' }, today);
    expect(Object.keys(mailed)).toEqual(expect.arrayContaining(['/finalBill/address/line1', '/finalBill/address/postalCode']));
  });

  it('checks only the chosen type', () => {
    expect(validate({ ...move, phone: '' }, today)).toEqual({});
    expect(validate({ ...stop, startAddress: lakeview, startDate: '' }, today)).toEqual({});
  });
});

describe('toBody', () => {
  it('builds bodies with every field the contract requires', () => {
    for (const [form, schema] of [
      [start, schemas.NewStartRequest],
      [stop, schemas.NewStopRequest],
      [stop && { ...stop, finalBillDelivery: 'MAIL' as const, forwardingAddress: lakeview }, schemas.NewStopRequest],
      [move, schemas.NewMoveRequest],
    ] as const) {
      expect(missingRequired(toBody(form), schema as Schema)).toEqual([]);
    }
  });

  it('matches the contract examples exactly', () => {
    expect(toBody(move)).toEqual({
      type: 'MOVE',
      stop: { serviceAddressId: 'SA-0001', date: '2026-12-19' },
      start: { address: { line1: '118 Lakeview Drive', city: 'New Albany', state: 'OH', postalCode: '43054' }, date: '2026-12-19' },
      notifyEmail: true,
    });
    expect(toBody({ ...stop, finalBillDelivery: 'MAIL', forwardingAddress: lakeview })).toMatchObject({
      finalBill: { delivery: 'MAIL', address: { line1: '118 Lakeview Drive' } },
      finalReading: 'REMOTE',
    });
    expect(toBody(stop)).toMatchObject({ finalBill: { delivery: 'EMAIL' } });
  });

  it('is stable: the same form gives the same JSON', () => {
    expect(JSON.stringify(toBody({ ...move }))).toBe(JSON.stringify(toBody(move)));
  });
});

it('formats dates without a timezone shift', () => {
  expect(formatDate('2026-12-19')).toBe('December 19, 2026');
});
