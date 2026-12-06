import { readFile } from 'node:fs/promises';
import { describe, expect, it } from 'vitest';
import { parse } from 'yaml';
import { server } from '../src/test/server';
import { examples, handlers, operations, respondWith } from '../src/api/generated/mocks';
import { schemas } from '../src/api/generated/schemas';
import { collectOperations, deref, OUT_DIR, REJECTED_EVENT_PATH, rejectReasonTexts, renderMocks, renderSchemas, SPEC_PATH } from './gen-api.mjs';
import { REJECT_REASON_TEXT } from '../src/api/generated/rejectReasons';

const spec = parse(await readFile(SPEC_PATH, 'utf8'), { maxAliasCount: -1 });
const origin = 'http://localhost:5183';
const rejectedEvent = JSON.parse(await readFile(REJECTED_EVENT_PATH, 'utf8'));

describe('gen-api', () => {
  it('reads only the public spec, which has no internal endpoint', () => {
    expect(SPEC_PATH).toMatch(/contracts\/account-api\.openapi\.yaml$/);
    expect(Object.keys(spec.paths).filter((p) => p.startsWith('/internal'))).toEqual([]);
    expect(renderMocks(spec)).not.toContain('/internal');
  });

  it('makes one handler per operation, each with a 2xx default example', () => {
    const ops = collectOperations(spec);
    const specOps = Object.values(spec.paths).flatMap((item) =>
      ['get', 'put', 'post', 'delete', 'patch'].filter((m) => item[m]),
    );
    expect(Object.keys(ops)).toHaveLength(specOps.length);
    expect(handlers).toHaveLength(specOps.length);
    for (const op of Object.values(ops)) expect(op.examples[op.defaultExample].status).toBeLessThan(300);
    // The default is the first-listed 2xx example: part of the contract with the UI lane.
    expect(ops.getMe.defaultExample).toBe('customer');
    expect(ops.checkAddress.defaultExample).toBe('serviceable');
  });

  it('turns path templates into MSW params and names error examples by status', () => {
    expect(operations.getServiceRequest.path).toBe('/service-requests/:id');
    expect(Object.keys(examples.getServiceRequest)).toEqual(
      expect.arrayContaining(['sentToBilling', 'confirmed', 'rejected', '404', '401', '403', '429']),
    );
    expect(Object.keys(examples.createServiceRequest)).toEqual(expect.arrayContaining(['default', '400', '409', '422']));
  });

  it('serves the default examples, with the design sample data', async () => {
    server.use(...handlers);
    const me = await (await fetch(`${origin}/api/me`)).json();
    expect(me).toMatchObject({ name: 'Jordan Rivera', accountId: '0000-1234-56', roles: ['customer'] });
    const sr = await (await fetch(`${origin}/api/service-requests/SR-10482`)).json();
    expect(sr.status).toBe('SENT_TO_BILLING');
    expect(sr.details.stop.address.line1).toBe('42 Elm Street');
  });

  it('lets a test swap in a named example, errors as problem+json', async () => {
    server.use(respondWith('getServiceRequest', 'rejected'));
    const rejected = await (await fetch(`${origin}/api/service-requests/SR-10482`)).json();
    expect(rejected.rejection.reasonCode).toBe('ADDRESS_NOT_SERVICEABLE');
    expect(rejected.timeline.at(-1).step).toBe('REJECTED');

    server.use(respondWith('getServiceRequest', '404'));
    const notFound = await fetch(`${origin}/api/service-requests/SR-99999`);
    expect(notFound.status).toBe(404);
    expect(notFound.headers.get('content-type')).toContain('application/problem+json');
  });

  it('writes the contract\'s schemas verbatim, so forms read limits from the yaml', () => {
    expect(schemas).toEqual(spec.components.schemas);
    expect(schemas.Address.properties.postalCode.pattern).toBe(spec.components.schemas.Address.properties.postalCode.pattern);
    expect(renderSchemas(spec)).not.toContain('/internal');
  });

  it('throws when two examples of one operation would share a name (NIS-38)', () => {
    const ex = (v) => ({ examples: { default: { value: v } } });
    const clash = { paths: { '/x': { get: { operationId: 'getX', responses: {
      200: { content: { 'application/json': ex(1) } },
      201: { content: { 'application/json': ex(2) } },
    } } } } };
    expect(() => collectOperations(clash)).toThrow(/getX.*default/);
  });

  it('refuses external and unresolved $refs', () => {
    expect(() => deref(spec, { $ref: './cis-internal.openapi.yaml#/x' })).toThrow(/only local/);
    expect(() => deref(spec, { $ref: '#/components/schemas/Nope' })).toThrow(/unresolved/);
  });
});

// NIS-12: the ops reject form sends the code's canned text, so the clerk's preview must be exactly what
// the customer is shown. Each check below fails the build rather than letting the two drift.
describe('gen-api reject reasons', () => {
  const clone = () => structuredClone(rejectedEvent);
  const rulesOf = (event) => event.properties.data.allOf;

  it('reads one canned text per RejectReasonCode from the rejected event schema', () => {
    expect(REJECTED_EVENT_PATH).toMatch(/contracts\/events\/service-request\.rejected\.v1\.schema\.json$/);
    expect(Object.keys(REJECT_REASON_TEXT)).toEqual(spec.components.schemas.RejectReasonCode.enum);
    expect(REJECT_REASON_TEXT.ADDRESS_NOT_SERVICEABLE).toBe("We don't provide gas service at that address.");
    expect(REJECT_REASON_TEXT.OTHER).toBe("We couldn't complete this request. Please call us.");
  });

  it('throws when a code has no text', () => {
    const event = clone();
    event.properties.data.allOf = rulesOf(event).filter((r) => r.if.properties.reasonCode.const !== 'ACCOUNT_ISSUE');
    expect(() => rejectReasonTexts(spec, event)).toThrow(/no canned text for reason code\(s\) ACCOUNT_ISSUE/);
  });

  it('throws when a code has two texts', () => {
    const event = clone();
    rulesOf(event).push(structuredClone(rulesOf(event)[0]));
    expect(() => rejectReasonTexts(spec, event)).toThrow(/more than one text/);
  });

  it("throws when a text is not one of the event's reasonText values", () => {
    const event = clone();
    rulesOf(event)[1].then.properties.reasonText.const = 'Free text a clerk typed';
    expect(() => rejectReasonTexts(spec, event)).toThrow(/not one of the event's reasonText values/);
  });

  it("throws when the event's codes differ from the API's", () => {
    const event = clone();
    event.properties.data.properties.reasonCode.enum.push('NEW_CODE');
    expect(() => rejectReasonTexts(spec, event)).toThrow(/differ from RejectReasonCode/);
  });

  it('emits only the map, never the schema', async () => {
    const generated = await readFile(`${OUT_DIR}/rejectReasons.ts`, 'utf8');
    expect(generated).not.toContain('allOf');
    expect(generated).not.toContain('$schema');
  });
});
