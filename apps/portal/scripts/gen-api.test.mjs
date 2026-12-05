import { readFile } from 'node:fs/promises';
import { describe, expect, it } from 'vitest';
import { parse } from 'yaml';
import { server } from '../src/test/server';
import { examples, handlers, operations, respondWith } from '../src/api/generated/mocks';
import { schemas } from '../src/api/generated/schemas';
import { collectOperations, deref, renderMocks, renderSchemas, SPEC_PATH } from './gen-api.mjs';

const spec = parse(await readFile(SPEC_PATH, 'utf8'), { maxAliasCount: -1 });
const origin = 'http://localhost:5183';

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

  it('refuses external and unresolved $refs', () => {
    expect(() => deref(spec, { $ref: './cis-internal.openapi.yaml#/x' })).toThrow(/only local/);
    expect(() => deref(spec, { $ref: '#/components/schemas/Nope' })).toThrow(/unresolved/);
  });
});
