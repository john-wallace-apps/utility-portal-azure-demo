import type { components } from '../api/generated/schema';
import { schemas } from '../api/generated/schemas';

// The wizard's form model, its validation and the request body it builds.
//
// Field limits (required, lengths, patterns) are READ from the ratified contract through the
// generated `schemas` constant, never copied. Three rules the contract states only in prose are
// written here, each pointing at its yaml line in contracts/account-api.openapi.yaml:
//   - FinalBill: `address` is required when `delivery` is MAIL;
//   - dates must be in the future (the 422 example on POST /service-requests);
//   - START requires meterAccess (NewStartRequest.required), so its phone is required.
// The server is the guard; this validation is for the customer.

export type NewServiceRequest = components['schemas']['NewServiceRequest'];
export type RequestType = NewServiceRequest['type'];
export type FinalReading = components['schemas']['FinalReading'];
export type Delivery = components['schemas']['FinalBill']['delivery'];

export interface AddressForm {
  line1: string;
  line2: string;
  city: string;
  state: string;
  postalCode: string;
}

/** One flat form shared by the three types, so switching type keeps what was typed. */
export interface WizardForm {
  type: RequestType | null;
  startAddress: AddressForm;
  startDate: string;
  stopAddressId: string;
  stopDate: string;
  phone: string;
  notes: string;
  finalBillDelivery: Delivery;
  forwardingAddress: AddressForm;
  finalReading: FinalReading | '';
  notifyEmail: boolean;
}

export const emptyAddress: AddressForm = { line1: '', line2: '', city: '', state: '', postalCode: '' };

export const emptyForm: WizardForm = {
  type: null,
  startAddress: emptyAddress,
  startDate: '',
  stopAddressId: '',
  stopDate: '',
  phone: '',
  notes: '',
  finalBillDelivery: 'EMAIL',
  forwardingAddress: emptyAddress,
  finalReading: '',
  notifyEmail: true, // NotifyEmail's contract default
};

/** Field messages keyed by the request body's JSON pointer, as the server's 422 `errors[].pointer`. */
export type FieldErrors = Record<string, string>;

interface StringSchema {
  readonly minLength?: number;
  readonly maxLength?: number;
  readonly pattern?: string;
}

const PATTERN_MESSAGES: Record<string, string> = {
  state: 'Use the 2-letter state code, like OH.',
  postalCode: 'Enter a 5-digit ZIP code.',
};

/** Checks one string against its contract schema; returns a message or null. */
function checkString(field: string, label: string, value: string, schema: StringSchema, required: boolean): string | null {
  // Compare what will be SENT: toAddress uppercases the state, so "oh" is valid.
  const v = field === 'state' ? value.trim().toUpperCase() : value.trim();
  if (v === '') return required ? `Enter ${label}.` : null;
  if (schema.minLength !== undefined && v.length < schema.minLength) return `Enter ${label}.`;
  if (schema.maxLength !== undefined && v.length > schema.maxLength) return `Use ${schema.maxLength} characters or fewer.`;
  if (schema.pattern !== undefined && !new RegExp(schema.pattern).test(v)) return PATTERN_MESSAGES[field] ?? `Check ${label}.`;
  return null;
}

const ADDRESS_LABELS: Record<keyof AddressForm, string> = {
  line1: 'a street address',
  line2: 'the second address line',
  city: 'a city',
  state: 'a state',
  postalCode: 'a ZIP code',
};

/** Address errors under `prefix` (e.g. `/start/address`), from the contract's Address schema. */
export function validateAddress(address: AddressForm, prefix: string): FieldErrors {
  const errors: FieldErrors = {};
  const required: readonly string[] = schemas.Address.required;
  for (const key of Object.keys(ADDRESS_LABELS) as (keyof AddressForm)[]) {
    const schema = schemas.Address.properties[key] as StringSchema;
    const message = checkString(key, ADDRESS_LABELS[key], address[key], schema, required.includes(key));
    if (message) errors[`${prefix}/${key}`] = message;
  }
  return errors;
}

export const isAddressComplete = (address: AddressForm) => Object.keys(validateAddress(address, '')).length === 0;

/** "In the future": strictly after the customer's local today (`YYYY-MM-DD`); the server decides at submit. */
function checkDate(value: string, today: string, what: string): string | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return `Choose a ${what} date.`;
  return value > today ? null : `The ${what} date must be in the future.`;
}

/** Every message for the chosen type's fields, keyed by body pointer. Empty means it can go to review. */
export function validate(form: WizardForm, today: string): FieldErrors {
  const errors: FieldErrors = {};
  const add = (pointer: string, message: string | null) => {
    if (message) errors[pointer] = message;
  };
  const hasStart = form.type === 'START' || form.type === 'MOVE';
  const hasStop = form.type === 'STOP' || form.type === 'MOVE';

  if (hasStart) {
    Object.assign(errors, validateAddress(form.startAddress, '/start/address'));
    add('/start/date', checkDate(form.startDate, today, 'start'));
  }
  if (hasStop) {
    add('/stop/serviceAddressId', form.stopAddressId ? null : 'Choose the address to stop.');
    add('/stop/date', checkDate(form.stopDate, today, 'stop'));
  }
  if (form.type === 'START') {
    const meter = schemas.MeterAccess.properties;
    add('/meterAccess/phone', checkString('phone', 'a contact phone', form.phone, meter.phone, true));
    add('/meterAccess/notes', checkString('notes', 'access notes', form.notes, meter.notes, false));
  }
  if (form.type === 'STOP') {
    // FinalBill (yaml FinalBill.description): address required when delivery is MAIL.
    if (form.finalBillDelivery === 'MAIL') Object.assign(errors, validateAddress(form.forwardingAddress, '/finalBill/address'));
    add('/finalReading', form.finalReading ? null : 'Choose how the final reading is taken.');
  }
  return errors;
}

function toAddress(a: AddressForm): components['schemas']['Address'] {
  const address: components['schemas']['Address'] = {
    line1: a.line1.trim(),
    city: a.city.trim(),
    state: a.state.trim().toUpperCase(),
    postalCode: a.postalCode.trim(),
  };
  if (a.line2.trim()) address.line2 = a.line2.trim();
  return address;
}

/**
 * The contract body for a valid form. Built field by field in a fixed order, so
 * JSON.stringify(toBody(form)) is a stable comparison for "the same reviewed body".
 */
export function toBody(form: WizardForm): NewServiceRequest {
  const start = () => ({ address: toAddress(form.startAddress), date: form.startDate });
  const stop = () => ({ serviceAddressId: form.stopAddressId, date: form.stopDate });
  switch (form.type) {
    case 'START': {
      const meterAccess: components['schemas']['MeterAccess'] = { phone: form.phone.trim() };
      if (form.notes.trim()) meterAccess.notes = form.notes.trim();
      return { type: 'START', start: start(), meterAccess, notifyEmail: form.notifyEmail };
    }
    case 'STOP':
      return {
        type: 'STOP',
        stop: stop(),
        finalBill:
          form.finalBillDelivery === 'MAIL'
            ? { delivery: 'MAIL', address: toAddress(form.forwardingAddress) }
            : { delivery: 'EMAIL' },
        finalReading: form.finalReading as FinalReading,
        notifyEmail: form.notifyEmail,
      };
    case 'MOVE':
      return { type: 'MOVE', stop: stop(), start: start(), notifyEmail: form.notifyEmail };
    default:
      throw new Error('toBody: no request type chosen');
  }
}

/** The customer's local today as `YYYY-MM-DD`. */
export function localToday(now = new Date()): string {
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}

/** Formats a `YYYY-MM-DD` date for display ("December 19, 2026"), without a timezone shift. */
export function formatDate(value: string): string {
  const [y, m, d] = value.split('-').map(Number);
  return new Date(y, m - 1, d).toLocaleDateString('en-US', { month: 'long', day: 'numeric', year: 'numeric' });
}

export function formatAddress(a: components['schemas']['Address']): string {
  return [a.line1, a.line2, a.city, `${a.state} ${a.postalCode}`].filter(Boolean).join(', ');
}
