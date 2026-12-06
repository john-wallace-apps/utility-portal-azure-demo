import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';
import { schemas } from '../api/generated/schemas';
import { QUARANTINE_REASON_TEXT, quarantineReasonText } from './display';

// AC #2 (NIS-13): the portal's quarantine texts are payment-file.md's, exactly. Three places hold the six
// texts (payment-file.md, PaymentReason.java, this map); this test ties the portal's copy to the doc and
// the API's enum, as PaymentReasonContractTest does for Java, with the same row pattern.

const doc = readFileSync(resolve(__dirname, '../../../../docs/contracts/payment-file.md'), 'utf8');
const ROW = /^\| QUARANTINED \| `([A-Z_]+)` \| (.+?) \|$/gm;
const fromDoc = Object.fromEntries([...doc.matchAll(ROW)].map((m) => [m[1], m[2]]));

describe('quarantine reason texts', () => {
  it('payment-file.md has exactly six quarantine rows (so a pattern that matches nothing cannot pass)', () => {
    expect(Object.keys(fromDoc)).toHaveLength(6);
  });

  it("the doc's codes are the API's QuarantinedRow.reasonCode enum and the portal map's keys", () => {
    const apiCodes = [...schemas.QuarantinedRow.properties.reasonCode.enum].sort();
    expect(Object.keys(fromDoc).sort()).toEqual(apiCodes);
    expect(Object.keys(QUARANTINE_REASON_TEXT).sort()).toEqual(apiCodes);
  });

  it('each text is the doc text, character for character', () => {
    expect(QUARANTINE_REASON_TEXT).toEqual(fromDoc);
  });

  it('an unknown code shows as itself, never a blank (NIS-7)', () => {
    expect(quarantineReasonText('NEW_CODE')).toBe('NEW_CODE');
    expect(quarantineReasonText('BAD_DATE')).toBe('Payment date is missing, malformed or in the future');
  });
});
