import { Alert, Box, Button, FormControlLabel, Switch, TextField, Typography } from '@mui/material';
import type { UseQueryResult } from '@tanstack/react-query';
import { useState } from 'react';
import { schemas } from '../../api/generated/schemas';
import { useSaveOpsSettings, type OpsSettings } from '../../ops/queries';
import { Panel, QueryPanel } from '../shared/panels';

// The Mock CIS auto-confirm switch and delay (NIS-12), for unattended demos. The delay's limits come
// from the contract (schemas.ts), never copied. PUT replaces both fields, so Save sends both.

const DELAY = schemas.OpsSettings.properties.autoConfirmDelaySeconds;

export function AutoConfirmPanel({ query }: { query: UseQueryResult<OpsSettings> }) {
  // Above the form, so "Saved" survives the remount that the stored values' new key causes.
  const save = useSaveOpsSettings();
  return (
    <Panel title="Auto-confirm">
      <QueryPanel query={query} what="auto-confirm settings">
        {(stored) => <SettingsForm key={`${stored.autoConfirm}:${stored.autoConfirmDelaySeconds}`} stored={stored} save={save} />}
      </QueryPanel>
    </Panel>
  );
}

function SettingsForm({ stored, save }: { stored: OpsSettings; save: ReturnType<typeof useSaveOpsSettings> }) {
  const [autoConfirm, setAutoConfirm] = useState(stored.autoConfirm);
  const [delay, setDelay] = useState(String(stored.autoConfirmDelaySeconds));
  const seconds = /^\d+$/.test(delay) ? Number(delay) : NaN;
  const delayValid = Number.isInteger(seconds) && seconds >= DELAY.minimum && seconds <= DELAY.maximum;
  const dirty = autoConfirm !== stored.autoConfirm || seconds !== stored.autoConfirmDelaySeconds;

  // The inputs are disabled while a save is in flight, so an edit cannot reset() its outcome (NIS-49 O2).
  const saving = save.isPending;
  const edit = (apply: () => void) => { save.reset(); apply(); };
  return (
    <Box component="form" sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'flex-start', gap: 3, pb: 2 }}
      onSubmit={(e) => { e.preventDefault(); if (dirty && delayValid) save.mutate({ autoConfirm, autoConfirmDelaySeconds: seconds }); }}>
      <FormControlLabel label="Confirm requests automatically" sx={{ mt: 1 }}
        control={<Switch checked={autoConfirm} disabled={saving} onChange={(e) => edit(() => setAutoConfirm(e.target.checked))} />} />
      <TextField label="Delay (seconds)" size="small" value={delay} sx={{ width: 160 }} disabled={saving}
        slotProps={{ htmlInput: { inputMode: 'numeric' } }}
        error={!delayValid}
        helperText={delayValid ? `${DELAY.minimum} to ${DELAY.maximum}` : `Enter ${DELAY.minimum} to ${DELAY.maximum}`}
        onChange={(e) => edit(() => setDelay(e.target.value.trim()))} />
      <Button type="submit" variant="contained" disabled={!dirty || !delayValid || save.isPending} sx={{ mt: 0.25 }}>Save</Button>
      <Box sx={{ mt: 1 }} role="status">
        {save.isSuccess && !dirty && <Typography sx={{ fontSize: 14, color: 'success.main' }}>Saved</Typography>}
        {dirty && !save.isError && <Typography sx={{ fontSize: 14, color: 'text.secondary' }}>Unsaved changes</Typography>}
      </Box>
      {save.isError && <Alert severity="warning" sx={{ flexBasis: '100%' }}>We couldn't save the settings. Please try again.</Alert>}
    </Box>
  );
}
